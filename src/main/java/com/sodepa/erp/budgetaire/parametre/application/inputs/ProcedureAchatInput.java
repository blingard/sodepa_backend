package com.sodepa.erp.budgetaire.parametre.application.inputs;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * @param montant montant de l'achat, en FCFA
 * @param date    date de l'opération ; aujourd'hui si absente
 */
public record ProcedureAchatInput(BigDecimal montant, LocalDate date) {
}
