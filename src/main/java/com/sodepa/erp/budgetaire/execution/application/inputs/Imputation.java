package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.util.UUID;

/** Montant porté sur une ligne, en FCFA, strictement positif. */
public record Imputation(UUID ligneId, long montant) {
}
