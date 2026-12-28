package com.sodepa.erp.budgetaire.projet.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record MotifProjetRequest(@NotBlank(message = "Indiquez le motif") @Size(max = 1000) String motif) {
}
