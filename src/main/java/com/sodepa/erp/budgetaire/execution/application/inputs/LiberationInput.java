package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;

/**
 * Libération d'un visa abandonné : tout son reliquat revient au disponible.
 *
 * @param cleVisa clé de la mise de côté à libérer
 */
public record LiberationInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleVisa) {
}
