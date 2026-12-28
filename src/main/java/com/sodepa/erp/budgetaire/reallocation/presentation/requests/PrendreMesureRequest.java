package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Mesure conservatoire du DG, avec sa justification (RG-BUD-017). */
public record PrendreMesureRequest(@NotBlank(message = "Justifiez la mesure conservatoire") @Size(max = 2000) String justification,
                                   boolean regularisationCa) {
}
