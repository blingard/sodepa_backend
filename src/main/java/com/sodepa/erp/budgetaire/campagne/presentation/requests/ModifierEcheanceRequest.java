package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** Corps de la requête. */
public record ModifierEcheanceRequest(@NotNull(message = "Indiquez la nouvelle échéance") LocalDate echeance) {
}
