package com.sodepa.erp.budgetaire.liquidation.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;

import java.util.List;
import java.util.UUID;

/**
 * Bon complémentaire à établir pour l'écart d'une facture.
 *
 * @param imputations lignes qui portent l'écart ; nulles si le bon initial n'en a qu'une
 */
public record ComplementInput(UUID liquidationId, List<ImputationLigne> imputations) {
}
