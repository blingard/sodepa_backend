package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.projet.application.VoletBudget;

import java.util.UUID;

/** @param ligneId nul pour une nouvelle ligne */
public record LigneProposeeInput(PropositionInput proposition, UUID ligneId, VoletBudget volet, UUID structureId, UUID elementId, UUID natureId, UUID sourceId, Long montant, String justification) {
}
