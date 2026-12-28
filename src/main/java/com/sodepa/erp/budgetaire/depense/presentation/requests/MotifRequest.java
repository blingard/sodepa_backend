package com.sodepa.erp.budgetaire.depense.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Motif d'un refus, d'une libération ou d'une annulation. */
public record MotifRequest(@NotBlank(message = "Indiquez le motif") @Size(max = 1000) String motif) {
}
