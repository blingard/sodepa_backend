package com.sodepa.erp.budgetaire.cloture.infrastructure.entities;

/** Ce qu'un exercice laisse derrière lui au 31 décembre (US-BUD-407). */
public enum NatureReste {
    /** Visa accordé, sans bon d'engagement : à consommer ou à libérer. */
    MISE_DE_COTE("Mise de côté ouverte"),
    /** Bon d'engagement pas entièrement liquidé : à liquider, à annuler ou à reporter. */
    ENGAGEMENT("Engagement non liquidé"),
    /** Dépense liquidée et pas payée : à payer, ou à reporter comme dette. */
    PAIEMENT("Liquidation non payée"),
    /** Encaissement sans ligne de produits : à imputer ou à annuler. */
    ENCAISSEMENT("Encaissement à imputer");

    private final String libelle;

    NatureReste(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
