package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import jakarta.validation.constraints.NotNull;

import java.util.Set;
import java.util.UUID;

/** Points vérifiés ; ceux qui n'y figurent pas sont décochés. */
public record ControlerEngagementRequest(@NotNull(message = "Indiquez les points vérifiés") Set<UUID> pointsVerifies) {
}
