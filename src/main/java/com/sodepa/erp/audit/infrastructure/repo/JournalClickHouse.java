package com.sodepa.erp.audit.infrastructure.repo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Écrit les traces d'audit dans ClickHouse, par lots (#284).
 *
 * <p>ClickHouse est fait pour peu d'insertions de beaucoup de lignes : une requête
 * par trace plafonnait à une quinzaine par seconde. Un lot part en une seule
 * insertion, que ClickHouse applique entière ou pas du tout.</p>
 *
 * <p>Deux sortes d'échec, à ne pas confondre :</p>
 * <ul>
 *   <li><b>ClickHouse n'est pas en état d'écrire</b> (arrêté, mémoire pleine…) : la méthode lève une
 *       {@link SQLException}, l'appelant garde ses traces et réessaie plus tard ;</li>
 *   <li><b>une trace est refusée</b> alors que ClickHouse répond : elle est isolée en coupant le lot en deux, et
 *       rendue à l'appelant. Les autres sont écrites : une trace illisible ne bloque pas le journal.</li>
 * </ul>
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class JournalClickHouse {

    /** Une trace et son identifiant, stable d'un essai à l'autre : il évite de l'écrire deux fois. */
    public record Trace<T>(UUID id, T contenu) {
    }

    /**
     * Refus passagers de ClickHouse, qui répond encore à une requête simple : délai dépassé (159),
     * trop de requêtes (202), réseau (209, 210), mémoire (241), lecture seule (242), disque plein (243),
     * trop de morceaux à fusionner (252), requête annulée (394), table en cours d'arrêt (218, 236).
     */
    private static final Set<Integer> PASSAGERS = Set.of(159, 202, 209, 210, 218, 236, 241, 242, 243, 252, 394);

    /** Marge, en secondes, autour des dates d'un lot : un fuseau mal réglé ne doit pas cacher une trace déjà écrite. */
    private static final long MARGE = 2 * 86_400L;

    private final ClickHouseManager clickHouse;

    /**
     * Écrit un lot.
     *
     * @param dejaTente vrai si une de ces traces a pu être écrite par un essai précédent dont la réponse s'est perdue
     * @return les traces que ClickHouse refuse ; toutes les autres sont écrites
     * @throws SQLException ClickHouse ne peut pas écrire pour l'instant ; tout ou partie du lot reste à écrire
     */
    public <T> List<Trace<T>> ecrire(TableJournal<T> table, List<Trace<T>> traces, boolean dejaTente) throws SQLException {
        List<Trace<T>> refusees = new ArrayList<>();
        Map<UUID, Trace<T>> lot = new LinkedHashMap<>();
        for (Trace<T> trace : traces) {
            if (table.complete().test(trace.contenu())) {
                lot.putIfAbsent(trace.id(), trace);
            } else {
                refusees.add(trace);
            }
        }
        ecrireLot(table, List.copyOf(lot.values()), dejaTente, refusees);
        return refusees;
    }

    private <T> void ecrireLot(TableJournal<T> table, List<Trace<T>> lot, boolean dejaTente, List<Trace<T>> refusees)
            throws SQLException {
        if (lot.isEmpty()) {
            return;
        }
        try {
            inserer(table, dejaTente ? sansLesDejaEcrites(table, lot) : lot);
        } catch (SQLException | RuntimeException e) {
            if (passager(e) || !clickHouse.probeAvailability()) {
                clickHouse.journalAVerifier();
                throw e instanceof SQLException s ? s : new SQLException(e.getMessage(), e);
            }
            if (lot.size() == 1) {
                log.warn("[AUDIT] Trace {} refusée par ClickHouse ({}) : {}", lot.getFirst().id(), table.nom(), e.getMessage());
                refusees.add(lot.getFirst());
                return;
            }
            int moitie = lot.size() / 2;
            ecrireLot(table, lot.subList(0, moitie), true, refusees);
            ecrireLot(table, lot.subList(moitie, lot.size()), true, refusees);
        }
    }

    private <T> void inserer(TableJournal<T> table, List<Trace<T>> lot) throws SQLException {
        if (lot.isEmpty()) {
            return;
        }
        try (Connection conn = clickHouse.connexionDuJournal(); PreparedStatement ps = conn.prepareStatement(table.insertion())) {
            for (Trace<T> trace : lot) {
                table.valeurs().poser(ps, trace.id(), trace.contenu());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** La réponse d'une insertion peut se perdre alors qu'elle a abouti : on relit ce qui est déjà au journal. */
    private <T> List<Trace<T>> sansLesDejaEcrites(TableJournal<T> table, List<Trace<T>> lot) throws SQLException {
        long debut = lot.stream().mapToLong(t -> table.date().apply(t.contenu()).getTime()).min().orElseThrow() / 1000 - MARGE;
        long fin = lot.stream().mapToLong(t -> table.date().apply(t.contenu()).getTime()).max().orElseThrow() / 1000 + MARGE;
        Set<UUID> ecrites = identifiants(table, lot.stream().map(Trace::id).toList(), Math.max(0, debut), Math.max(0, fin));
        return lot.stream().filter(t -> !ecrites.contains(t.id())).toList();
    }

    private Set<UUID> identifiants(TableJournal<?> table, Collection<UUID> ids, long debut, long fin) throws SQLException {
        // Identifiants et bornes sont des UUID et des nombres : rien ne vient d'une saisie.
        String liste = ids.stream().map(id -> "'" + id + "'").collect(java.util.stream.Collectors.joining(","));
        String sql = "SELECT toString(id) FROM " + table.nom() + " WHERE " + table.colonneDate() + " BETWEEN toDateTime(" + debut
                + ") AND toDateTime(" + fin + ") AND id IN (" + liste + ")";
        Set<UUID> trouves = new HashSet<>();
        try (Connection conn = clickHouse.connexionDuJournal(); PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                trouves.add(UUID.fromString(rs.getString(1)));
            }
        }
        return trouves;
    }

    private static boolean passager(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof IOException || cause instanceof SQLException s && PASSAGERS.contains(s.getErrorCode())) {
                return true;
            }
            if (cause == cause.getCause()) {
                return false;
            }
        }
        return false;
    }
}
