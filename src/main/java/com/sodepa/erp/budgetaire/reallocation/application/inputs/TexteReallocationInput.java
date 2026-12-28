package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import java.util.UUID;

/** Geste qui ne demande qu'un texte : question, motif, avis de la DAF. */
public record TexteReallocationInput(UUID reallocationId, String texte) {
}
