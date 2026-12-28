package com.sodepa.erp.budgetaire.campagne.application;

/** Réunions que prévoit la procédure. */
public enum TypeReunion {
    CONCERTATION("Réunion de concertation"),
    TRAVAIL("Séance de travail"),
    DEBATS("Débats budgétaires");

    private final String libelle;

    TypeReunion(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
