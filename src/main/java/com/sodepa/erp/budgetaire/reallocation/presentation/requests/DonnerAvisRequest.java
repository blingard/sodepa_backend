package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import com.sodepa.erp.budgetaire.reallocation.application.SensAvis;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Avis motivé du comité, sur les cinq points de la procédure. */
public record DonnerAvisRequest(@NotNull(message = "Indiquez la date de la séance") LocalDate seanceLe,
                                @NotEmpty(message = "Indiquez les membres présents") List<@Size(max = 200) String> membres,
                                @NotNull(message = "Indiquez le sens de l'avis") SensAvis sens,
                                @NotBlank(message = "Motivez l'avis sur l'opportunité") @Size(max = 1000) String opportunite,
                                @NotBlank(message = "Motivez l'avis sur la régularité") @Size(max = 1000) String regularite,
                                @NotBlank(message = "Motivez l'avis sur la soutenabilité") @Size(max = 1000) String soutenabilite,
                                @NotBlank(message = "Motivez l'avis sur la priorité") @Size(max = 1000) String priorite,
                                @NotBlank(message = "Motivez l'avis sur le financement") @Size(max = 1000) String financement) {
}
