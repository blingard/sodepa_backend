package com.sodepa.erp.organigramme.infrastructure.adapter.regles;

import com.sodepa.erp.organigramme.application.inputs.CreerObjectifInput;
import com.sodepa.erp.organigramme.application.inputs.CreerTypeStructureInput;
import com.sodepa.erp.organigramme.application.inputs.CreerVersionOrganigrammeInput;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Créations du cadre de l'organigramme, sous circuit.
 *
 * <ul>
 *   <li>Type de structure : même libellé, doublon probable. Son code reste
 *   tiré du libellé quand il n'est pas saisi (DIRECTION, SERVICE…) : les
 *   unités le nomment ; saisi, il ne doit pas être déjà pris.</li>
 *   <li>Version d'organigramme : son numéro se saisit et est unique en base,
 *   doublon certain.</li>
 * </ul>
 */
@Configuration
public class ReglesCreationStructuresOrganigramme {

    public static final String TYPE_STRUCTURE = "TYPE_STRUCTURE";
    public static final String VERSION = "VERSION_ORGANIGRAMME";
    public static final String OBJECTIF = "OBJECTIF_UNITE";

    private final JdbcTemplate jdbc;

    public ReglesCreationStructuresOrganigramme(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Bean
    public RegleSimple<CreerTypeStructureInput> regleCreationTypeStructure() {
        return new RegleSimple<>(TYPE_STRUCTURE, CreerTypeStructureInput.class,
                (f, c) -> {
                    if (vide(f.libelle())) {
                        c.refuser("libelle", "CHAMP_OBLIGATOIRE", "Le libellé du type de structure est obligatoire.");
                    }
                    if (!vide(f.code()) && compter("SELECT count(*) FROM types_structures WHERE upper(code) = upper(?)",
                            f.code().strip()) > 0) {
                        c.refuser("code", "CODE_DEJA_UTILISE", "Un type de structure porte déjà ce code.");
                    }
                    if (f.typeParentId() != null
                            && compter("SELECT count(*) FROM types_structures WHERE id = ?", f.typeParentId()) == 0) {
                        c.refuser("typeParentId", "TYPE_INTROUVABLE", "Le type parent n'existe pas.");
                    }
                },
                f -> vide(f.libelle()) ? null
                        : CleDoublon.probable("libelle", "libellé de type de structure", CleMetier.de(f.libelle())),
                parCle(jdbc, "types_structures", "code || ' — ' || libelle", colonnes("libelle")));
    }

    @Bean
    public RegleSimple<CreerVersionOrganigrammeInput> regleCreationVersionOrganigramme() {
        return new RegleSimple<>(VERSION, CreerVersionOrganigrammeInput.class,
                (f, c) -> {
                    if (vide(f.numeroVersion())) {
                        c.refuser("numeroVersion", "CHAMP_OBLIGATOIRE", "Le numéro de version est obligatoire.");
                    }
                    if (vide(f.libelle())) {
                        c.refuser("libelle", "CHAMP_OBLIGATOIRE", "Le libellé de la version est obligatoire.");
                    }
                    if (f.dateEffet() == null) {
                        c.refuser("dateEffet", "CHAMP_OBLIGATOIRE", "La date d'effet est obligatoire.");
                    }
                },
                f -> vide(f.numeroVersion()) ? null
                        : CleDoublon.certaine("numeroVersion", "numéro de version", CleMetier.de(f.numeroVersion())),
                parCle(jdbc, "organigramme_versions", "numero_version || ' — ' || libelle", colonnes("numero_version")));
    }

    private int compter(String sql, Object valeur) {
        Integer n = jdbc.queryForObject(sql, Integer.class, valeur);
        return n != null ? n : 0;
    }

    /**
     * Objectif d'unité : même intitulé pour la même unité et le même
     * exercice, doublon probable. L'unité doit exister et la cible être
     * positive.
     */
    @Bean
    public RegleSimple<CreerObjectifInput> regleCreationObjectifUnite() {
        return new RegleSimple<>(OBJECTIF, CreerObjectifInput.class,
                (f, c) -> {
                    if (f.uniteId() == null) {
                        c.refuser("uniteId", "CHAMP_OBLIGATOIRE", "L'unité est obligatoire.");
                    } else if (!Boolean.TRUE.equals(jdbc.queryForObject(
                            "SELECT EXISTS (SELECT 1 FROM unites_organisationnelles WHERE id = ?)", Boolean.class, f.uniteId()))) {
                        c.refuser("uniteId", "UNITE_INTROUVABLE", "Cette unité n'existe pas.");
                    }
                    if (vide(f.intitule())) {
                        c.refuser("intitule", "CHAMP_OBLIGATOIRE", "L'intitulé de l'objectif est obligatoire.");
                    }
                    if (f.valeurCible() == null) {
                        c.refuser("valeurCible", "CHAMP_OBLIGATOIRE", "La valeur cible est obligatoire.");
                    } else if (f.valeurCible().signum() < 0) {
                        c.refuser("valeurCible", "VALEUR_INVALIDE", "La valeur cible ne peut pas être négative.");
                    }
                },
                f -> f.uniteId() == null || vide(f.intitule()) ? null
                        : CleDoublon.probable("intitule", "objectif de cette unité pour l'exercice",
                        CleMetier.de(f.uniteId(), f.intitule(), anneeDe(f))),
                parCle(jdbc, "objectifs_unites", "intitule || ' — ' || annee_exercice",
                        colonnes("CAST(unite_id AS varchar)", "intitule", "CAST(annee_exercice AS varchar)")));
    }

    /** Exercice de l'objectif : celui saisi, sinon l'année en cours, comme à la création. */
    private static String anneeDe(CreerObjectifInput f) {
        return String.valueOf(f.anneeExercice() != null ? f.anneeExercice() : java.time.LocalDate.now().getYear());
    }
}
