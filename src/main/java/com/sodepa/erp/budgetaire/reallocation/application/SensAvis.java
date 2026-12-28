package com.sodepa.erp.budgetaire.reallocation.application;

/** Sens de l'avis du comité : il éclaire le DG, il ne le lie pas (H-26). */
public enum SensAvis {
    FAVORABLE("Favorable"),
    RESERVE("Favorable avec réserves"),
    DEFAVORABLE("Défavorable");

    private final String libelle;

    SensAvis(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
