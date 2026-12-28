package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.time.Instant;

/** Exécution d'une réallocation, et la version du budget qu'elle a établie. */
public record ExecutionReallocationOutput(String executeeParNom, Instant executeeLe, int versionRang,
                                          TableauRectifieOutput tableau) {
}
