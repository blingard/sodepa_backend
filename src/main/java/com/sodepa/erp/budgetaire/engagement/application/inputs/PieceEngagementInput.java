package com.sodepa.erp.budgetaire.engagement.application.inputs;

import java.util.UUID;

/** Pièce désignée d'un bon. */
public record PieceEngagementInput(UUID engagementId, UUID pieceId) {
}
