package com.sodepa.erp.budgetaire.liquidation.infrastructure.entities;

public enum TypeLiquidation {
    /** Facture ou pièces justificatives reçues. */
    FACTURE("Facture"),
    /** Avance d'une mission, due dès la signature (RG-BUD-037). */
    AVANCE("Avance de mission"),
    /** Solde d'une facture, couvert par un bon complémentaire (US-BUD-215). */
    COMPLEMENT("Solde de facture");

    private final String libelle;

    TypeLiquidation(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
