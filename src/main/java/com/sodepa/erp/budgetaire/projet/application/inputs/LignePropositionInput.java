package com.sodepa.erp.budgetaire.projet.application.inputs;

import java.util.UUID;

/** Désigne une ligne d'une proposition. */
public record LignePropositionInput(PropositionInput proposition, UUID ligneId) {
}
