package com.sodepa.erp.budgetaire.importation.application.inputs;

import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Versions importées d'un exercice, les plus récentes d'abord. */
public record ListerVersionsBudgetInput(UUID exerciceId, Pageable pageable) {
}
