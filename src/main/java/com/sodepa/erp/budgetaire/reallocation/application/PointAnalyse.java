package com.sodepa.erp.budgetaire.reallocation.application;

/**
 * Ce que la note technique et financière vérifie ([PB] III 3 c, étape 2).
 *
 * <p>
 * Le disponible n'y est pas : l'ERP le calcule. Deux points, s'ils ne sont pas
 * satisfaits, portent la demande devant le Conseil d'Administration ; les
 * autres éclairent la décision sans la bloquer.
 * </p>
 */
public enum PointAnalyse {
    OBJET_SOCIAL("Conforme à l'objet social de la SODEPA", null),
    TRESORERIE("Sans tension de trésorerie", null),
    PASSATION_MARCHES("Sans incidence sur le plan de passation des marchés", null),
    PERFORMANCE("Sans incidence sur le plan de performance (PPA)", CritereClassement.PERFORMANCE),
    EQUILIBRE("Sans incidence sur l'équilibre général du budget voté", CritereClassement.EQUILIBRE);

    private final String libelle;
    private final CritereClassement critere;

    PointAnalyse(String libelle, CritereClassement critere) {
        this.libelle = libelle;
        this.critere = critere;
    }

    public String libelle() {
        return libelle;
    }

    /** Critère rempli quand le point n'est pas satisfait ; nul s'il n'en déclenche aucun. */
    public CritereClassement critere() {
        return critere;
    }
}
