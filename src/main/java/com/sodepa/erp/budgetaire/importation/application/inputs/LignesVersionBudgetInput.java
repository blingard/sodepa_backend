package com.sodepa.erp.budgetaire.importation.application.inputs;

import org.springframework.data.domain.Pageable;

import java.util.UUID;

/** Lignes d'une version, dans l'ordre du fichier. */
public record LignesVersionBudgetInput(UUID versionId, Pageable pageable) {
}
