package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record MotifCampagneRequest(@NotBlank(message = "Indiquez le motif") @Size(max = 1000) String motif) {
}
