package com.sodepa.erp.budgetaire.ecart.infrastructure.entities;

/** Écart entre le budget et son exécution, à expliquer dans le rapport du mois (US-BUD-403). */
public enum NatureEcart {
    /** Liquidé au-delà du crédit de la ligne : la paie, surtout, qu'une ligne insuffisante n'arrête pas. */
    DEPASSEMENT("Dépassement"),
    /** Engagé loin de ce que le crédit laissait attendre à ce mois de l'année. */
    ECONOMIE("Économie");

    private final String libelle;

    NatureEcart(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
