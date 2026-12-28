package com.sodepa.erp.budgetaire.recette.infrastructure.entities;

/** Suivi budgétaire d'un encaissement ; la recette, elle, est toujours acquise (RG-BUD-026). */
public enum EtatEncaissement {
    /** Aucune ligne de produits ne lui correspond, ou plusieurs : quelqu'un la choisit. */
    A_IMPUTER("À imputer"),
    IMPUTE("Imputé"),
    /** Enregistré par erreur ; son imputation est annulée au journal. */
    ANNULE("Annulé");

    private final String libelle;

    EtatEncaissement(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
