package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

/**
 * Nature d'une opération budgétaire : ce que l'appelant demande au budget
 * (F-BUD-035). Une opération écrit un ou plusieurs mouvements ; un engagement,
 * par exemple, libère le reliquat de son visa puis engage.
 */
public enum TypeOperation {
    /** Ouverture des crédits par la décision exécutoire (US-BUD-103). */
    OUVERTURE,
    /** Visa budgétaire : met de côté (RG-BUD-023). */
    MISE_DE_COTE,
    /** Visa abandonné : son reliquat revient au disponible. */
    LIBERATION,
    /** Bon d'engagement signé : consomme son visa et engage. */
    ENGAGEMENT,
    /** Annulation de tout ou partie d'un engagement (RG-BUD-036). */
    DESENGAGEMENT,
    /** Mouvements inverses d'une opération erronée (RG-BUD-032). */
    CORRECTION
}
