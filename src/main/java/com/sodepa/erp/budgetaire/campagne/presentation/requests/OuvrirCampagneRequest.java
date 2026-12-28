package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Corps de la requête. */
public record OuvrirCampagneRequest(@NotNull(message = "Indiquez l'exercice à préparer") Integer annee,
                                     @NotBlank(message = "Indiquez la référence de la circulaire") @Size(max = 100)
                                     String circulaireReference,
                                     @NotNull(message = "Indiquez la date de réception de la circulaire")
                                     LocalDate circulaireRecueLe,
                                     @Size(max = 4000) String orientations) {
}
