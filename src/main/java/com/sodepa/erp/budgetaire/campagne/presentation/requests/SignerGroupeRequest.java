package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record SignerGroupeRequest(@NotBlank(message = "Indiquez le numéro de la décision") @Size(max = 50) String reference) {
}
