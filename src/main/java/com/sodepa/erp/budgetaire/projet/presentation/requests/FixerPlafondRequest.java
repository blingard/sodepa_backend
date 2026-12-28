package com.sodepa.erp.budgetaire.projet.presentation.requests;

import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/** Corps de la requête. */
public record FixerPlafondRequest(UUID programmeId, UUID structureId, @PositiveOrZero Long montant) {
}
