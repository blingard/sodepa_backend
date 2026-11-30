package com.sodepa.erp.budgetaire.parametre.application.inputs;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Nouvelle valeur datée d'un paramètre.
 *
 * @param code          code du paramètre, tel qu'il figure dans l'URL
 * @param valeur        nouvelle valeur
 * @param dateEffet     date à partir de laquelle elle s'applique, postérieure à aujourd'hui
 * @param acteReference note de service ou décision qui la fonde
 */
public record ProgrammerValeurInput(String code, BigDecimal valeur, LocalDate dateEffet, String acteReference) {
}
