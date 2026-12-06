package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;

/**
 * Correction d'une opération erronée par ses mouvements inverses (RG-BUD-032).
 *
 * @param cleOperationCorrigee clé de l'opération à annuler
 * @param motif                obligatoire : il explique la correction dans l'historique
 */
public record CorrectionInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleOperationCorrigee,
                              String motif) {
}
