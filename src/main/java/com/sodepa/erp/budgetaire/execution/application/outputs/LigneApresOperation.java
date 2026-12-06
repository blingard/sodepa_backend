package com.sodepa.erp.budgetaire.execution.application.outputs;

import java.util.UUID;

/** Disponible d'une ligne après l'opération, en FCFA. */
public record LigneApresOperation(UUID ligneId, long disponible) {
}
