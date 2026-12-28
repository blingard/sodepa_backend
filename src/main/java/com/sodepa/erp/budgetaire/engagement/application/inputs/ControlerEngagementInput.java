package com.sodepa.erp.budgetaire.engagement.application.inputs;

import java.util.Set;
import java.util.UUID;

/** Points de la liste de contrôle que l'agent coche ; un point absent est décoché. */
public record ControlerEngagementInput(UUID engagementId, Set<UUID> pointsVerifies) {
}
