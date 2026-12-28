package com.sodepa.erp.budgetaire.recette.infrastructure.entities;

/** Où la recette est entrée. */
public enum LieuEncaissement {
    CAISSE_A("Caisse A"),
    BANQUE("Banque");

    private final String libelle;

    LieuEncaissement(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
