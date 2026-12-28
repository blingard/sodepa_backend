package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.reallocation.application.DecisionDg;

import java.util.UUID;

/** Décision du DG ; un rejet ou une demande de complément s'expliquent. */
public record DeciderReallocationInput(UUID reallocationId, DecisionDg decision, String commentaire) {
}
