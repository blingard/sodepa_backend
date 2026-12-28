package com.sodepa.erp.budgetaire.indicateur.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/** Valeur atteinte d'un indicateur à la fin d'un trimestre. */
public record SaisirValeurIndicateurRequest(@NotNull(message = "Indiquez l'année") Integer annee,
                                            @NotNull(message = "Indiquez le trimestre") Integer trimestre,
                                            @NotNull(message = "Indiquez l'élément") UUID elementId,
                                            @NotBlank(message = "Indiquez l'indicateur") @Size(max = 255) String indicateur,
                                            @NotNull(message = "Indiquez la valeur atteinte") @PositiveOrZero
                                            BigDecimal valeur,
                                            @Size(max = 1000) String commentaire) {
}
