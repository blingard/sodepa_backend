package com.sodepa.erp.budgetaire.reallocation.application;

/** Où en est une demande de réallocation (§ 5 de la spécification). */
public enum EtatReallocation {
    /** Reçue, en attente de la note technique et financière. */
    SOUMISE("À analyser"),
    /** Le Service du Budget ou le DG attend une réponse du demandeur. */
    COMPLEMENT_DEMANDE("Complément demandé"),
    /** Note jointe : la DAF propose. */
    ANALYSEE("Analysée"),
    AU_COMITE("Au comité"),
    A_DECIDER("À décider par le DG"),
    EN_ATTENTE_TUTELLE("En attente de la tutelle"),
    /** Approuvée par le DG, niveau 3 : la résolution du CA la rend exécutable. */
    EN_ATTENTE_CA("En attente du CA"),
    A_EXECUTER("À exécuter"),
    /** Exécution refusée : le disponible de la ligne source a baissé depuis la décision. */
    A_REVOIR("À revoir par le budget"),
    EXECUTEE("Exécutée"),
    /** Mesure conservatoire exécutée, que le CA doit encore régulariser (RG-BUD-017). */
    A_REGULARISER_CA("À régulariser par le CA"),
    /** Rejetée par le DG ou classée sans suite. */
    REJETEE("Rejetée"),
    ABANDONNEE("Abandonnée");

    private final String libelle;

    EtatReallocation(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    /** Le crédit a changé de ligne. */
    public boolean executee() {
        return this == EXECUTEE || this == A_REGULARISER_CA;
    }

    /** Close sans effet : elle ne compte plus dans le cumul de la ligne source. */
    public boolean sansEffet() {
        return this == REJETEE || this == ABANDONNEE;
    }
}
