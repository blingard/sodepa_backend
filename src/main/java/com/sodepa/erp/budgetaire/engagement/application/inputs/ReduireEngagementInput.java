package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;

import java.util.List;
import java.util.UUID;

/** Montants rendus au disponible, ligne par ligne. */
public record ReduireEngagementInput(UUID engagementId, List<ImputationLigne> imputations, String motif) {
}
