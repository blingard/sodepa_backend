package com.sodepa.erp.budgetaire.projet.application;

/** Plans que le Service du Budget complète avant de les joindre ; les autres annexes se lisent dans les lignes (US-BUD-514). */
public enum TypeAnnexe {
    TRESORERIE("Plan de trésorerie", 12),
    FINANCEMENT("Plan de financement", 1);

    private final String libelle;
    private final int colonnes;

    TypeAnnexe(String libelle, int colonnes) {
        this.libelle = libelle;
        this.colonnes = colonnes;
    }

    public String libelle() {
        return libelle;
    }

    /** Montants par rangée : douze mois, ou l'année. */
    public int colonnes() {
        return colonnes;
    }
}
