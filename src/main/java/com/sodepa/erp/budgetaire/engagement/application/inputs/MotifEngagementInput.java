package com.sodepa.erp.budgetaire.engagement.application.inputs;

import java.util.UUID;

/** Refus ou annulation motivés. */
public record MotifEngagementInput(UUID engagementId, String motif) {
}
