package com.sodepa.erp.budgetaire.plan.application.outputs;

import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;

import java.util.List;

/**
 * Différences entre deux plans de codification.
 *
 * @param de     version de départ
 * @param a      version d'arrivée ; {@code null} quand on compare à la nomenclature du jour
 * @param totaux nombre d'éléments créés, modifiés, réactivés, retirés et inchangés
 * @param ecarts écarts par type puis par code, avec les valeurs avant et après
 */
public record ComparaisonPlanOutput(VersionPlanOutput de, VersionPlanOutput a, TotauxPlanOutput totaux,
                                    List<EcartPlan> ecarts) {
}
