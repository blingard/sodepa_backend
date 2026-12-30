package com.sodepa.erp.budgetaire.campagne.application;

/**
 * Les 25 étapes de la préparation du budget ([PB] § 4.2), avec leur délai en
 * jours ouvrés depuis l'étape précédente.
 *
 * <p>
 * Le rang d'une étape est son numéro dans la procédure. L'étape 6 n'y a pas de
 * délai : elle suit la précédente le jour même, et la DPD la reporte au besoin.
 * </p>
 */
public enum EtapeCampagne {
    LETTRE_CIRCULAIRE("Préparation de la lettre-circulaire", ActeurCampagne.DPD, "DPD, CSPP",
            "Projet de lettre-circulaire", 15),
    SIGNATURE_LETTRE("Signature de la lettre-circulaire", ActeurCampagne.DIRECTION_GENERALE, "Directeur Général",
            "Lettre-circulaire signée", 2),
    DIFFUSION_LETTRE("Diffusion de la lettre-circulaire", ActeurCampagne.SECRETARIAT_DG, "Secrétariat DG, courrier",
            "Lettre-circulaire diffusée", 1),
    PROJET_DECISION_GROUPE("Projet de décision créant le groupe de travail", ActeurCampagne.DPD, "DPD, CSPP",
            "Projet de décision", 2),
    SIGNATURE_DECISION_GROUPE("Signature de la décision du groupe de travail", ActeurCampagne.DIRECTION_GENERALE,
            "Directeur Général", "Décision signée", 2),
    CONVOCATION("Convocation de la réunion de concertation", ActeurCampagne.DPD, "DPD", "Convocations", 0),
    CONCERTATION("Réunion de concertation et validation du chronogramme", ActeurCampagne.DIRECTION_GENERALE,
            "Directeur Général", "Compte rendu et chronogramme validé", 1),
    EVALUATION("Rapport d'évaluation de l'exécution du budget", ActeurCampagne.EVALUATEURS,
            "DCAI, CSPP, contrôle de gestion, Service du Budget", "Rapport d'évaluation", 5),
    REVISION_CDMT("Révision des CDMT", ActeurCampagne.CHEFS_DE_PROGRAMME, "Chefs de programme", "CDMT révisés", 5),
    CONSOLIDATION_CDMT("Consolidation des CDMT", ActeurCampagne.DPD, "CSPP, CEA", "CDMT consolidé", 5),
    PROJET_PERFORMANCE("Élaboration des projets de performance", ActeurCampagne.CHEFS_DE_PROGRAMME,
            "Chefs de programme", "Projets de performance", 5),
    CONSOLIDATION_PPA("Consolidation du projet de performance annuel", ActeurCampagne.DPD, "CSPP, CEA",
            "Avant-projet de PPA", 3),
    VALIDATION_PPA("Validation de l'avant-projet de PPA", ActeurCampagne.GROUPE_DE_TRAVAIL, "Groupe de travail",
            "Avant-projet de PPA validé", 1),
    DECLINAISON_TACHES("Déclinaison des activités en tâches", ActeurCampagne.CHEFS_DE_PROGRAMME, "Chefs de programme",
            "Tâches et indicateurs", 5),
    BUDGETISATION_TACHES("Budgétisation des tâches", ActeurCampagne.CHEFS_DE_PROGRAMME, "Chefs de programme",
            "Projet de PPA budgétisé", 5),
    AVANT_PROJETS("Transmission des avant-projets des unités", ActeurCampagne.UNITES, "Chefs d'unité",
            "Avant-projets de budget", 2),
    CONSOLIDATION_BUDGET("Consolidation des avant-projets", ActeurCampagne.GROUPE_DE_TRAVAIL,
            "Groupe de travail, Service du Budget", "Projet de budget consolidé", 3),
    INTEGRATION("Validation et intégration des avant-projets", ActeurCampagne.GROUPE_DE_TRAVAIL, "Groupe de travail",
            "Avant-projets validés et intégrés", 3),
    DEBATS("Débats budgétaires", ActeurCampagne.CHEFS_DE_PROGRAMME, "Chefs de programme, groupe de travail",
            "Projet de budget arbitré", 3),
    VALIDATION_INTERNE("Validation interne du projet de budget", ActeurCampagne.DIRECTION_GENERALE,
            "Directeur Général", "Projet de budget validé", 1),
    APPROBATION_CA("Approbation par le Conseil d'Administration", ActeurCampagne.SECRETARIAT_DG,
            "Conseil d'Administration", "Résolution du CA", 1),
    DECISION_EXECUTOIRE("Décision rendant le budget exécutoire", ActeurCampagne.DIRECTION_GENERALE,
            "Directeur Général", "Décision exécutoire", 2),
    TRANSMISSION("Transmission du budget aux chefs de programme et au Service du Budget",
            ActeurCampagne.SECRETARIAT_DG, "Secrétariat DG", "Budget transmis", 1),
    PROJET_CODIFICATION("Projet de plan de codification", ActeurCampagne.SERVICE_DU_BUDGET,
            "Service du Budget, SDFBM, DPD, DAF", "Projet de plan de codification", 10),
    SIGNATURE_CODIFICATION("Signature du plan de codification", ActeurCampagne.DIRECTION_GENERALE,
            "Directeur Général", "Plan de codification signé", 2);

    private final String libelle;
    private final ActeurCampagne acteur;
    private final String responsables;
    private final String livrable;
    private final int delai;

    EtapeCampagne(String libelle, ActeurCampagne acteur, String responsables, String livrable, int delai) {
        this.libelle = libelle;
        this.acteur = acteur;
        this.responsables = responsables;
        this.livrable = livrable;
        this.delai = delai;
    }

    public int numero() {
        return ordinal() + 1;
    }

    public static EtapeCampagne de(int numero) {
        return values()[numero - 1];
    }

    public String libelle() {
        return libelle;
    }

    public ActeurCampagne acteur() {
        return acteur;
    }

    /** Comme la procédure les nomme. */
    public String responsables() {
        return responsables;
    }

    public String livrable() {
        return livrable;
    }

    /** Un rapport se lit : dire qu'il est fait ne suffit pas (#278). */
    public boolean pieceObligatoire() {
        return this == EVALUATION;
    }

    /** Jours ouvrés depuis l'échéance précédente. */
    public int delai() {
        return delai;
    }
}
