package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

public enum EtatBonCommande {
    /** Signé et transmis au Service des Marchés. */
    TRANSMIS,
    /** Délai d'exécution dépassé, fournisseur mis en demeure. */
    EN_DEMEURE,
    /** Livré : une facture a été liquidée. */
    EXECUTE,
    ANNULE
}
