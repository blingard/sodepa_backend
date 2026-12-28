package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.util.UUID;

/** Ligne citée par une réallocation. */
public record LigneReallocationOutput(UUID ligneId, String reference, String element, String nature, UUID structureId,
                                      String structure) {
}
