package com.sodepa.erp.budgetaire.cloture.application.inputs;

import org.springframework.data.domain.Pageable;

/** Page des restes d'un exercice. */
public record ListerRestesInput(Integer annee, Pageable pageable) {
}
