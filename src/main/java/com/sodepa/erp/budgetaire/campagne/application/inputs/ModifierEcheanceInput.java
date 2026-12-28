package com.sodepa.erp.budgetaire.campagne.application.inputs;

import java.time.LocalDate;

/** Nouvelle échéance d'une étape. */
public record ModifierEcheanceInput(Integer annee, int numero, LocalDate echeance) {
}
