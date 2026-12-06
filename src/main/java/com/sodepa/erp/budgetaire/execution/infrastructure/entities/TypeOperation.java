package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

/**
 * Nature d'une opération budgétaire : ce que l'appelant demande au budget
 * (F-BUD-035). Une opération écrit un ou plusieurs mouvements ; un engagement,
 * par exemple, libère le reliquat de son visa puis engage.
 */
public enum TypeOperation {
    /** Ouverture des crédits par la décision exécutoire (US-BUD-103). */
    OUVERTURE("Ouverture"),
    /** Visa budgétaire : met de côté (RG-BUD-023). */
    MISE_DE_COTE("Mise de côté"),
    /** Visa abandonné : son reliquat revient au disponible. */
    LIBERATION("Libération"),
    /** Bon d'engagement signé : consomme son visa et engage. */
    ENGAGEMENT("Engagement"),
    /** Annulation de tout ou partie d'un engagement (RG-BUD-036). */
    DESENGAGEMENT("Désengagement"),
    /** Mouvements inverses d'une opération erronée (RG-BUD-032). */
    CORRECTION("Correction");

    private final String libelle;

    TypeOperation(String libelle) {
        this.libelle = libelle;
    }

    /** Libellé français, celui des exports (US-BUD-114). */
    public String libelle() {
        return libelle;
    }
}
