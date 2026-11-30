package com.sodepa.erp.budgetaire.parametre.infrastructure.adapter;

import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.ValeurParametreEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Les valeurs non annulées de tous les paramètres, et la règle qui dit
 * laquelle s'applique à une date (RG-BUD-034).
 *
 * <p>
 * Sans accès à la base : l'adaptateur la construit depuis le dépôt, et peut
 * aussi en dériver une version hypothétique (avec une valeur de plus, ou de
 * moins) pour vérifier qu'une demande laisserait la table cohérente.
 * </p>
 */
public final class HistoriqueParametres {

    /** Par paramètre, ses valeurs de la plus ancienne à la plus récente. */
    private final Map<CodeParametre, List<ValeurParametreEntity>> valeurs = new EnumMap<>(CodeParametre.class);

    public HistoriqueParametres(Collection<ValeurParametreEntity> valeursNonAnnulees) {
        for (ValeurParametreEntity v : valeursNonAnnulees) {
            if (!v.isAnnulee()) {
                valeurs.computeIfAbsent(v.getCode(), c -> new ArrayList<>()).add(v);
            }
        }
        valeurs.values().forEach(l -> l.sort(Comparator.comparing(ValeurParametreEntity::getDateEffet)));
    }

    /** La valeur appliquée à une opération datée de {@code date} : la dernière dont l'effet ne la dépasse pas. */
    public Optional<ValeurParametreEntity> enVigueur(CodeParametre code, LocalDate date) {
        ValeurParametreEntity retenue = null;
        for (ValeurParametreEntity v : valeurs.getOrDefault(code, List.of())) {
            if (v.getDateEffet().isAfter(date)) {
                break;
            }
            retenue = v;
        }
        return Optional.ofNullable(retenue);
    }

    /** La prochaine valeur programmée après {@code date}, s'il y en a une. */
    public Optional<ValeurParametreEntity> prochaine(CodeParametre code, LocalDate date) {
        return valeurs.getOrDefault(code, List.of()).stream().filter(v -> v.getDateEffet().isAfter(date)).findFirst();
    }

    /** Une valeur non annulée de ce paramètre prend-elle déjà effet ce jour-là ? */
    public boolean dateOccupee(CodeParametre code, LocalDate date) {
        return valeurs.getOrDefault(code, List.of()).stream().anyMatch(v -> v.getDateEffet().equals(date));
    }

    /** L'historique tel qu'il serait avec cette valeur en plus. */
    public HistoriqueParametres avec(ValeurParametreEntity ajoutee) {
        List<ValeurParametreEntity> toutes = toutes();
        toutes.add(ajoutee);
        return new HistoriqueParametres(toutes);
    }

    /** L'historique tel qu'il serait sans cette valeur. */
    public HistoriqueParametres sans(UUID retiree) {
        List<ValeurParametreEntity> toutes = toutes();
        toutes.removeIf(v -> v.getId().equals(retiree));
        return new HistoriqueParametres(toutes);
    }

    /**
     * Première date, à partir de {@code depuis}, où les valeurs du groupe ne
     * sont pas strictement croissantes, avec ces valeurs.
     *
     * <p>
     * Il suffit d'examiner {@code depuis} et chaque date d'effet postérieure
     * d'un membre du groupe : entre deux de ces dates, rien ne change.
     * </p>
     */
    public Optional<Incoherence> premiereIncoherence(CodeParametre.GroupeOrdonne groupe, LocalDate depuis) {
        List<CodeParametre> membres = groupe.membres();
        TreeSet<LocalDate> dates = new TreeSet<>();
        dates.add(depuis);
        for (CodeParametre membre : membres) {
            for (ValeurParametreEntity v : valeurs.getOrDefault(membre, List.of())) {
                if (v.getDateEffet().isAfter(depuis)) {
                    dates.add(v.getDateEffet());
                }
            }
        }
        for (LocalDate date : dates) {
            BigDecimal precedente = null;
            CodeParametre codePrecedent = null;
            for (CodeParametre membre : membres) {
                Optional<ValeurParametreEntity> v = enVigueur(membre, date);
                if (v.isEmpty()) {
                    continue;
                }
                if (precedente != null && v.get().getValeur().compareTo(precedente) <= 0) {
                    return Optional.of(new Incoherence(groupe, date, codePrecedent, precedente, membre,
                            v.get().getValeur()));
                }
                precedente = v.get().getValeur();
                codePrecedent = membre;
            }
        }
        return Optional.empty();
    }

    /**
     * La tranche d'achat d'un montant à une date : la plus haute dont le seuil
     * est atteint. Un seuil sans valeur à cette date est ignoré.
     */
    public TrancheAchat trancheAchat(BigDecimal montant, LocalDate date) {
        TrancheAchat retenue = TrancheAchat.SANS_COMMANDE;
        for (TrancheAchat tranche : TrancheAchat.values()) {
            if (tranche.seuil() == null) {
                continue;
            }
            Optional<ValeurParametreEntity> seuil = enVigueur(tranche.seuil(), date);
            if (seuil.isPresent() && montant.compareTo(seuil.get().getValeur()) >= 0) {
                retenue = tranche;
            }
        }
        return retenue;
    }

    private List<ValeurParametreEntity> toutes() {
        List<ValeurParametreEntity> toutes = new ArrayList<>();
        valeurs.values().forEach(toutes::addAll);
        return toutes;
    }

    /** Deux paramètres d'un groupe dont l'ordre serait rompu à une date. */
    public record Incoherence(CodeParametre.GroupeOrdonne groupe, LocalDate date, CodeParametre avant,
                              BigDecimal valeurAvant, CodeParametre apres, BigDecimal valeurApres) {
    }
}
