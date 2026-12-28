package com.sodepa.erp.budgetaire.programmation.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record RenvoyerDossierRequest(@NotBlank(message = "Indiquez le motif du renvoi") @Size(max = 1000) String motif) {
}
