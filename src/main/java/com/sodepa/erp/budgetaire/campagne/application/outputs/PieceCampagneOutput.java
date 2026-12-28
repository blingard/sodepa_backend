package com.sodepa.erp.budgetaire.campagne.application.outputs;

import java.time.Instant;
import java.util.UUID;

/** Pièce consultable de la campagne. */
public record PieceCampagneOutput(UUID id, String nom, String deposeePar, Instant deposeeLe) {
}
