package com.sodepa.erp.budgetaire.parametre.application.outputs;

/** Situation d'une valeur de paramètre à la date de lecture. */
public enum EtatValeurParametre {
    /** La valeur appliquée aux opérations de ce jour. */
    EN_VIGUEUR,
    /** Sa date d'effet n'est pas encore atteinte ; elle peut encore être annulée. */
    PROGRAMMEE,
    /** Une valeur plus récente l'a remplacée ; elle s'applique encore aux opérations de sa période. */
    REMPLACEE,
    /** Annulée avant d'entrer en vigueur ; elle ne s'est jamais appliquée. */
    ANNULEE
}
