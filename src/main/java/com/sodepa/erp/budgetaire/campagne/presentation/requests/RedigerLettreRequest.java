package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record RedigerLettreRequest(@Size(max = 4000) String orientations,
                                   @NotBlank(message = "Rédigez la lettre-circulaire") @Size(max = 8000) String lettre) {
}
