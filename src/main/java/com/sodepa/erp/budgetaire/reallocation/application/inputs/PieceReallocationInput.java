package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import java.util.UUID;

/** Pièce d'un dossier. */
public record PieceReallocationInput(UUID reallocationId, UUID pieceId) {
}
