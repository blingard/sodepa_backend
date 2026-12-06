package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;
import java.util.List;

/**
 * Ouverture ou mise de côté : des montants portés sur une ou plusieurs lignes.
 *
 * @param cle           clé d'idempotence de l'appelant, unique pour cette opération (RG-BUD-031)
 * @param piece         pièce d'origine
 * @param dateOperation date de l'acte ; aujourd'hui si nulle
 * @param imputations   une ligne au plus une fois
 */
public record OperationInput(String cle, PieceOrigine piece, LocalDate dateOperation, List<Imputation> imputations) {
}
