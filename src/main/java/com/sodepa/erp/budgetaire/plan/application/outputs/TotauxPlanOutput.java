package com.sodepa.erp.budgetaire.plan.application.outputs;

/**
 * Totaux d'un rapport d'import.
 *
 * @param crees      éléments créés
 * @param modifies   éléments modifiés
 * @param reactives  éléments réactivés
 * @param retires    éléments retirés à la date d'effet
 * @param inchanges  éléments identiques au plan en vigueur
 */
public record TotauxPlanOutput(int crees, int modifies, int reactives, int retires, int inchanges) {
}
