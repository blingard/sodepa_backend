package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Question, motif ou avis, selon la route. */
public record TexteReallocationRequest(@NotBlank(message = "Ce texte est obligatoire") @Size(max = 2000) String texte) {
}
