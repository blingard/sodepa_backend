package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/** Corps de la requête. */
public record ConvoquerReunionRequest(@NotNull(message = "Choisissez le type de réunion") TypeReunion type,
                                      @NotBlank(message = "Indiquez l'objet de la réunion") @Size(max = 255) String objet,
                                      @NotNull(message = "Indiquez la date et l'heure") Instant prevueLe,
                                      @NotBlank(message = "Indiquez le lieu") @Size(max = 255) String lieu,
                                      @Size(max = 4000) String ordreDuJour) {
}
