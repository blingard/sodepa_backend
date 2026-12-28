package com.sodepa.erp.budgetaire.cloture.application.outputs;

import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReste;

import java.util.UUID;

/**
 * Un reste de l'exercice.
 *
 * @param objetId    visa, bon d'engagement ou encaissement
 * @param tiers      bénéficiaire ou payeur
 * @param traite     une dette reportée reste due, mais n'empêche plus la clôture
 * @param reportable le chef du budget peut en proposer le report
 */
public record ResteOutput(NatureReste nature, String natureLibelle, UUID objetId, String numero, String objet,
                          String tiers, String structure, long montant, boolean traite, boolean reportable) {
}
