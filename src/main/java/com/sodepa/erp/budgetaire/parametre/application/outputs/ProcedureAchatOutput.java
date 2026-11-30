package com.sodepa.erp.budgetaire.parametre.application.outputs;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * La procédure d'achat qu'impose un montant à une date.
 *
 * @param montant montant de l'achat, en FCFA
 * @param date    date de l'opération
 * @param tranche tranche retenue, avec ses bornes à cette date
 */
public record ProcedureAchatOutput(BigDecimal montant, LocalDate date, TrancheAchatOutput tranche) {
}
