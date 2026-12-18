package com.sodepa.erp.formation.infrastructure.adapter.regles;

import com.sodepa.erp.formation.application.EligibiliteReclassement;
import com.sodepa.erp.formation.presentation.requests.CreerActionFormationRequest;
import com.sodepa.erp.formation.presentation.requests.EnregistrerStagiaireRequest;
import com.sodepa.erp.formation.presentation.requests.InscrireEmployeFormationRequest;
import com.sodepa.erp.formation.presentation.requests.ProposerReclassementRequest;
import com.sodepa.erp.share.doublons.CleDoublon;
import com.sodepa.erp.share.doublons.CleMetier;
import com.sodepa.erp.share.doublons.Constats;
import com.sodepa.erp.share.doublons.RegleSimple;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static com.sodepa.erp.share.doublons.RegleSimple.vide;
import static com.sodepa.erp.share.doublons.RequetesDoublon.colonnes;
import static com.sodepa.erp.share.doublons.RequetesDoublon.parCle;

/**
 * Créations de la formation déjà sous circuit : action d'un plan,
 * inscription d'un agent, stagiaire, proposition de reclassement. Aucune
 * n'est couverte par une contrainte unique en base : leurs doublons sont
 * probables et se maintiennent avec un motif. Les codes (ACT-FORM, STG)
 * restent générés à la création, comme avant. Le reclassement refuse, dès la
 * vérification, l'agent ou la formation non éligibles ({@link EligibiliteReclassement}).
 */
@Configuration
public class ReglesCreationActivitesFormation {

    public static final String ACTION = "ACTION_FORMATION";
    public static final String INSCRIPTION = "INSCRIPTION_FORMATION";
    public static final String STAGIAIRE = "STAGIAIRE";
    public static final String RECLASSEMENT = "RECLASSEMENT_FORMATION";

    private final JdbcTemplate jdbc;
    private final EligibiliteReclassement eligibilite;

    public ReglesCreationActivitesFormation(JdbcTemplate jdbc, EligibiliteReclassement eligibilite) {
        this.jdbc = jdbc;
        this.eligibilite = eligibilite;
    }

    @Bean
    public RegleSimple<CreerActionFormationRequest> regleCreationActionFormation() {
        return new RegleSimple<>(ACTION, CreerActionFormationRequest.class,
                (f, c) -> {
                    if (f.getPlanId() == null) {
                        c.refuser("planId", "CHAMP_OBLIGATOIRE", "Le plan de formation est obligatoire.");
                    } else if (!existe("rh_formation_plans", f.getPlanId())) {
                        c.refuser("planId", "PLAN_INTROUVABLE", "Ce plan de formation n'existe pas.");
                    }
                    obligatoire(c, "theme", f.getTheme(), "Le thème de l'action est obligatoire.");
                    obligatoire(c, "domaine", f.getDomaine(), "Le domaine de l'action est obligatoire.");
                    if (f.getDateDebut() != null && f.getDateFin() != null && f.getDateFin().isBefore(f.getDateDebut())) {
                        c.refuser("dateFin", "PERIODE_INVALIDE", "La date de fin précède la date de début.");
                    }
                    if (f.getCoutEstimatifFcfa() != null && f.getCoutEstimatifFcfa().compareTo(BigDecimal.ZERO) < 0) {
                        c.refuser("coutEstimatifFcfa", "VALEUR_INVALIDE", "Le coût estimatif ne peut pas être négatif.");
                    }
                },
                f -> f.getPlanId() == null || vide(f.getTheme()) ? null
                        : CleDoublon.probable("theme", "thème de l'action dans ce plan", CleMetier.de(f.getPlanId(), f.getTheme())),
                parCle(jdbc, "rh_formation_actions", "code || ' — ' || theme",
                        colonnes("CAST(plan_id AS varchar)", "theme")));
    }

    @Bean
    public RegleSimple<InscrireEmployeFormationRequest> regleCreationInscriptionFormation() {
        return new RegleSimple<>(INSCRIPTION, InscrireEmployeFormationRequest.class,
                (f, c) -> {
                    if (f.getActionId() == null) {
                        c.refuser("actionId", "CHAMP_OBLIGATOIRE", "L'action de formation est obligatoire.");
                    } else if (!existe("rh_formation_actions", f.getActionId())) {
                        c.refuser("actionId", "ACTION_INTROUVABLE", "Cette action de formation n'existe pas.");
                    }
                    if (f.getEmployeId() == null) {
                        c.refuser("employeId", "CHAMP_OBLIGATOIRE", "L'agent est obligatoire.");
                    } else if (!existe("rh_employes", f.getEmployeId())) {
                        c.refuser("employeId", "EMPLOYE_INTROUVABLE", "Cet agent n'existe pas.");
                    }
                },
                f -> f.getActionId() == null || f.getEmployeId() == null ? null
                        : CleDoublon.probable("employeId", "agent déjà inscrit à cette action",
                        CleMetier.de(f.getActionId(), f.getEmployeId())),
                cle -> jdbc.query("SELECT CAST(p.id AS varchar), a.code || ' — ' || e.matricule || ' ' || e.nom "
                                + "FROM rh_formation_participations p JOIN rh_formation_actions a ON a.id = p.action_id "
                                + "JOIN rh_employes e ON e.id = p.employe_id "
                                + "WHERE sodepa_cle(CAST(p.action_id AS varchar)) || '|' || sodepa_cle(CAST(p.employe_id AS varchar)) = ?",
                        (rs, i) -> new Object[]{rs.getString(1), rs.getString(2)}, cle));
    }

    @Bean
    public RegleSimple<EnregistrerStagiaireRequest> regleCreationStagiaire() {
        return new RegleSimple<>(STAGIAIRE, EnregistrerStagiaireRequest.class,
                (f, c) -> {
                    obligatoire(c, "nomPrenomStagiaire", f.getNomPrenomStagiaire(), "Le nom du stagiaire est obligatoire.");
                    obligatoire(c, "structureAccueil", f.getStructureAccueil(), "La structure d'accueil est obligatoire.");
                    if (f.getTypeStage() == null) {
                        c.refuser("typeStage", "CHAMP_OBLIGATOIRE", "Le type de stage est obligatoire.");
                    }
                    if (f.getDateDebut() == null) {
                        c.refuser("dateDebut", "CHAMP_OBLIGATOIRE", "La date de début est obligatoire.");
                    }
                    if (f.getDateFin() == null) {
                        c.refuser("dateFin", "CHAMP_OBLIGATOIRE", "La date de fin est obligatoire.");
                    } else if (f.getDateDebut() != null && f.getDateFin().isBefore(f.getDateDebut())) {
                        c.refuser("dateFin", "PERIODE_INVALIDE", "La date de fin précède la date de début.");
                    }
                },
                f -> vide(f.getNomPrenomStagiaire()) || f.getDateDebut() == null ? null
                        : CleDoublon.probable("nomPrenomStagiaire", "stagiaire et date de début",
                        CleMetier.de(f.getNomPrenomStagiaire(), f.getDateDebut())),
                parCle(jdbc, "rh_stages", "code_dossier || ' — ' || nom_prenom_stagiaire",
                        colonnes("nom_prenom_stagiaire", "CAST(date_debut AS varchar)")));
    }

    @Bean
    public RegleSimple<ProposerReclassementRequest> regleCreationReclassement() {
        return new RegleSimple<>(RECLASSEMENT, ProposerReclassementRequest.class,
                (f, c) -> {
                    if (f.getEmployeId() == null) {
                        c.refuser("employeId", "CHAMP_OBLIGATOIRE", "L'agent est obligatoire.");
                    } else {
                        // Éligibilité (ancienneté >= 5 ans), dès la soumission : sans elle, le circuit échouerait à l'exécution.
                        java.util.List<java.time.LocalDate> embauches = jdbc.queryForList(
                                "SELECT date_embauche FROM rh_employes WHERE id = ?", java.time.LocalDate.class, f.getEmployeId());
                        if (embauches.isEmpty()) {
                            c.refuser("employeId", "EMPLOYE_INTROUVABLE", "Cet agent n'existe pas.");
                        } else {
                            String refus = eligibilite.refusAnciennete(embauches.getFirst());
                            if (refus != null) {
                                c.refuser("employeId", EligibiliteReclassement.ANCIENNETE_INSUFFISANTE, refus);
                            }
                        }
                    }
                    obligatoire(c, "intituleDiplomeFormation", f.getIntituleDiplomeFormation(),
                            "L'intitulé du diplôme ou de la formation est obligatoire.");
                    if (f.getDureeFormationMois() == null || f.getDureeFormationMois() <= 0) {
                        c.refuser("dureeFormationMois", "CHAMP_OBLIGATOIRE", "La durée de la formation est obligatoire.");
                    } else {
                        // Éligibilité (formation >= 18 mois).
                        String refus = eligibilite.refusDuree(f.getDureeFormationMois());
                        if (refus != null) {
                            c.refuser("dureeFormationMois", EligibiliteReclassement.DUREE_INSUFFISANTE, refus);
                        }
                    }
                    if (f.getNouvelleCategorie() == null) {
                        c.refuser("nouvelleCategorie", "CHAMP_OBLIGATOIRE", "La nouvelle catégorie est obligatoire.");
                    }
                    obligatoire(c, "nouvelEchelon", f.getNouvelEchelon(), "Le nouvel échelon est obligatoire.");
                    if (f.getNouvelleCategorie() != null && !vide(f.getNouvelEchelon())
                            && !Boolean.TRUE.equals(jdbc.queryForObject(
                            "SELECT EXISTS (SELECT 1 FROM rh_grille_salariale WHERE categorie = ? AND echelon = ?)",
                            Boolean.class, f.getNouvelleCategorie(), f.getNouvelEchelon()))) {
                        c.refuser("nouvelEchelon", "ECHELON_INTROUVABLE", "Cet échelon n'existe pas dans la grille salariale.");
                    }
                },
                f -> f.getEmployeId() == null || vide(f.getIntituleDiplomeFormation()) ? null
                        : CleDoublon.probable("intituleDiplomeFormation", "reclassement de cet agent pour ce diplôme",
                        CleMetier.de(f.getEmployeId(), f.getIntituleDiplomeFormation())),
                parCle(jdbc, "rh_formation_reclassements",
                        "intitule_diplome_formation || ' — ' || CAST(date_effet AS varchar)",
                        colonnes("CAST(employe_id AS varchar)", "intitule_diplome_formation")));
    }

    private boolean existe(String table, UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE id = ?)", Boolean.class, id));
    }

    private static void obligatoire(Constats c, String champ, String valeur, String message) {
        if (vide(valeur)) {
            c.refuser(champ, "CHAMP_OBLIGATOIRE", message);
        }
    }
}
