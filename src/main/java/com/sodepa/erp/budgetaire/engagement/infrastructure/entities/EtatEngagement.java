package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

/**
 * Cycle d'un bon d'engagement (§ 5 de la spécification). « Liquidé » et « payé »
 * suivent ses montants ; « signé » le rend non modifiable (RG-BUD-022).
 */
public enum EtatEngagement {
    /** Enregistré, crédit engagé ; pièces et contrôle à compléter, ou refusé et à corriger. */
    ETABLI("Établi"),
    /** Dans le circuit : {@code etape} dit de qui la décision est attendue. */
    EN_SIGNATURE("En signature"),
    SIGNE("Signé"),
    LIQUIDE_PARTIELLEMENT("Liquidé en partie"),
    LIQUIDE("Liquidé"),
    PAYE("Payé"),
    ANNULE("Annulé");

    private final String libelle;

    EtatEngagement(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    /** Signé et pas encore soldé : il se liquide, se réduit ou s'annule. */
    public boolean liquidable() {
        return this == SIGNE || this == LIQUIDE_PARTIELLEMENT;
    }
}
