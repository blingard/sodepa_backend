package com.sodepa.erp.budgetaire.cloture.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefuserClotureRequest(@NotBlank(message = "Indiquez le motif du refus") @Size(max = 1000) String motif) {
}
