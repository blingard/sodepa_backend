package com.sodepa.erp.budgetaire.liquidation.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;

import java.util.List;

/** Lignes qui portent l'écart d'une facture ; inutiles si le bon n'en a qu'une. */
public record ComplementRequest(@Valid List<ImputationRequest> imputations) {
}
