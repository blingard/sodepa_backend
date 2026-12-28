package com.sodepa.erp.budgetaire.cloture.infrastructure.entities;

public enum NatureReport {
    /** Le reste est désengagé ici et engagé sur l'exercice suivant (RG-BUD-032). */
    ENGAGEMENT,
    /** La dette reste sur l'exercice clos, où son paiement est encore constaté. */
    PAIEMENT
}
