package com.sodepa.erp.comptabilite.generale.infrastructure.adapter.regles;

import com.sodepa.erp.comptabilite.generale.infrastructure.entities.SchemaEcritureComptableEntity;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Paramétrage de la comptabilité générale créé sous circuit.
 *
 * <ul>
 *   <li>Exercice comptable : l'année est saisie et unique en base, doublon
 *   certain ; son code reste {@code EX-AAAA}.</li>
 *   <li>Schéma d'écriture : son code ({@code SEC-AAAA-NNNN}) est attribué à la
 *   création réelle ; un schéma de même type d'opération, même journal et
 *   mêmes comptes de débit et de crédit est un doublon probable. Journal et
 *   comptes sont vérifiés en base.</li>
 * </ul>
 */
@Configuration
public class ReglesCreationParametrageComptable {

    public static final String EXERCICE = "EXERCICE_COMPTABLE";
    public static final String SCHEMA = "SCHEMA_ECRITURE";

    private final JdbcTemplate jdbc;

    public ReglesCreationParametrageComptable(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** L'exercice s'ouvre par son année seule : le formulaire est l'année. */
    @Bean
    public RegleSimple<Integer> regleCreationExerciceComptable() {
        return new RegleSimple<>(EXERCICE, Integer.class,
                (annee, c) -> {
                    if (annee == null || annee < 2000 || annee > 2100) {
                        c.refuser("annee", "VALEUR_INVALIDE", "L'année de l'exercice doit être comprise entre 2000 et 2100.");
                    }
                },
                annee -> annee == null ? null : CleDoublon.certaine("annee", "année d'exercice", CleMetier.de(annee.toString())),
                parCle(jdbc, "compta_exercices", "code || ' — ' || libelle", colonnes("CAST(annee AS varchar)")));
    }

    @Bean
    public RegleSimple<SchemaEcritureComptableEntity> regleCreationSchemaEcriture() {
        return new RegleSimple<>(SCHEMA, SchemaEcritureComptableEntity.class,
                (f, c) -> {
                    obligatoire(c, "libelle", f.getLibelle(), "Le libellé du schéma est obligatoire.");
                    obligatoire(c, "typeOperation", f.getTypeOperation(), "Le type d'opération est obligatoire.");
                    reference(c, "codeJournal", f.getCodeJournal(), "journaux", true, "JOURNAL_INTROUVABLE", "Le journal n'existe pas.");
                    reference(c, "compteDebitCode", f.getCompteDebitCode(), "comptes", true, "COMPTE_INTROUVABLE", "Le compte de débit n'existe pas.");
                    reference(c, "compteCreditCode", f.getCompteCreditCode(), "comptes", true, "COMPTE_INTROUVABLE", "Le compte de crédit n'existe pas.");
                    reference(c, "compteTaxeCode", f.getCompteTaxeCode(), "comptes", false, "COMPTE_INTROUVABLE", "Le compte de taxe n'existe pas.");
                    reference(c, "compteRetenueAirCode", f.getCompteRetenueAirCode(), "comptes", false, "COMPTE_INTROUVABLE",
                            "Le compte de retenue AIR n'existe pas.");
                },
                f -> vide(f.getTypeOperation()) ? null
                        : CleDoublon.probable("typeOperation", "type d'opération, journal et comptes",
                        CleMetier.de(f.getTypeOperation(), f.getCodeJournal(), f.getCompteDebitCode(), f.getCompteCreditCode())),
                parCle(jdbc, "compta_schemas_ecritures", "code || ' — ' || libelle",
                        colonnes("type_operation", "code_journal", "compte_debit_code", "compte_credit_code")));
    }

    private void reference(Constats c, String champ, String code, String table, boolean obligatoire, String refus, String message) {
        if (vide(code)) {
            if (obligatoire) {
                c.refuser(champ, "CHAMP_OBLIGATOIRE", "Ce champ est obligatoire.");
            }
            return;
        }
        Integer n = jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE upper(code) = upper(?)", Integer.class, code.strip());
        if (n == null || n == 0) {
            c.refuser(champ, refus, message);
        }
    }

    private static void obligatoire(Constats c, String champ, String valeur, String message) {
        if (vide(valeur)) {
            c.refuser(champ, "CHAMP_OBLIGATOIRE", message);
        }
    }
}
