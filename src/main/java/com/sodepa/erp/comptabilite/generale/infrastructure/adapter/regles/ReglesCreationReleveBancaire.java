package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.application.inputs.LigneReleveInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ReleveManuelInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.SyncInput;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import java.util.function.Function;

import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Relevés bancaires, saisis ou synchronisés : un seul type, deux formulaires,
 * une même clé — la banque (le compte) et la date du relevé. Une saisie et
 * une synchronisation du même relevé se voient donc l'une l'autre, en base
 * comme en attente de validation.
 *
 * <ul>
 *   <li>Saisie manuelle : doublon probable, maintenu avec un motif (un
 *   relevé complémentaire du même jour reste possible).</li>
 *   <li>Synchronisation : doublon certain. Le relevé vient de la banque :
 *   le réimporter ne peut que dupliquer ses lignes. Lancée par le système
 *   (hors écran), l'opération s'exécute sans circuit humain et sans motif ;
 *   la clé certaine la bloque quand le relevé existe déjà.</li>
 * </ul>
 */
@Configuration
public class ReglesCreationReleveBancaire {

    public static final String TYPE = "RELEVE_BANCAIRE";

    private final JdbcTemplate jdbc;

    public ReglesCreationReleveBancaire(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<ReleveManuelInput> regleCreationReleveManuel() {
        return new RegleSimple<>(TYPE, ReleveManuelInput.class,
                (f, c) -> {
                    banque(c, f.banqueId());
                    date(c, f.dateReleve());
                    if (f.soldeInitial() == null) {
                        c.refuser("soldeInitial", "CHAMP_OBLIGATOIRE", "Le solde initial est obligatoire.");
                    }
                    if (f.soldeFinal() == null) {
                        c.refuser("soldeFinal", "CHAMP_OBLIGATOIRE", "Le solde final est obligatoire.");
                    }
                    if (f.lignes() == null || f.lignes().isEmpty()) {
                        c.refuser("lignes", "CHAMP_OBLIGATOIRE", "Le relevé doit compter au moins une ligne.");
                    } else if (f.soldeInitial() != null && f.soldeFinal() != null) {
                        BigDecimal mouvements = f.lignes().stream()
                                .map(LigneReleveInput::montant)
                                .filter(java.util.Objects::nonNull)
                                .reduce(BigDecimal.ZERO, BigDecimal::add);
                        if (f.soldeInitial().add(mouvements).compareTo(f.soldeFinal()) != 0) {
                            c.refuser("soldeFinal", "SOLDES_INCOHERENTS",
                                    "Le solde final ne correspond pas au solde initial augmenté des mouvements ("
                                            + f.soldeInitial().add(mouvements).toPlainString() + ").");
                        }
                    }
                },
                f -> cle(f.banqueId(), f.dateReleve(), false),
                existants());
    }

    @Bean
    public RegleSimple<SyncInput> regleCreationReleveSynchronise() {
        return new RegleSimple<>(TYPE, SyncInput.class,
                (f, c) -> {
                    banque(c, f.banqueId());
                    date(c, f.dateReleve());
                    if (f.soldeInitial() == null) {
                        c.refuser("soldeInitial", "CHAMP_OBLIGATOIRE", "Le solde initial est obligatoire.");
                    }
                },
                f -> cle(f.banqueId(), f.dateReleve(), true),
                existants());
    }

    private static CleDoublon cle(UUID banqueId, LocalDate date, boolean certaine) {
        if (banqueId == null || date == null) {
            return null;
        }
        String valeur = CleMetier.de(banqueId, date);
        return certaine
                ? CleDoublon.certaine("dateReleve", "relevé de cette banque à cette date", valeur)
                : CleDoublon.probable("dateReleve", "relevé de cette banque à cette date", valeur);
    }

    private Function<String, java.util.List<Object[]>> existants() {
        return parCle(jdbc, "releves_bancaires", "'Relevé du ' || CAST(date_releve AS varchar)",
                colonnes("CAST(banque_id AS varchar)", "CAST(date_releve AS varchar)"));
    }

    private void banque(Constats c, UUID banqueId) {
        if (banqueId == null) {
            c.refuser("banqueId", "CHAMP_OBLIGATOIRE", "La banque est obligatoire.");
        } else if (!Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM banques WHERE id = ?)", Boolean.class, banqueId))) {
            c.refuser("banqueId", "BANQUE_INTROUVABLE", "Cette banque n'existe pas.");
        }
    }

    private static void date(Constats c, LocalDate date) {
        if (date == null) {
            c.refuser("dateReleve", "CHAMP_OBLIGATOIRE", "La date du relevé est obligatoire.");
        } else if (date.isAfter(LocalDate.now())) {
            c.refuser("dateReleve", "DATE_FUTURE", "Un relevé ne peut pas être daté du futur.");
        }
    }
}
