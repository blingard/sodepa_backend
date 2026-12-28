package com.sodepa.erp.budgetaire.reallocation.application;

/** Tutelle saisie d'une réallocation d'incidence stratégique ou financière importante (H-27). */
public enum Tutelle {
    TECHNIQUE("Tutelle technique"),
    FINANCIERE("Tutelle financière");

    private final String libelle;

    Tutelle(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
