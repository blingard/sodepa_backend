package com.sodepa.erp.budgetaire.projet.presentation.requests;

import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Corps de la requête. */
public record LigneProposeeRequest(@NotNull(message = "Choisissez le volet") VoletBudget volet, UUID structureId,
                                   @NotNull(message = "Choisissez l'élément du programme") UUID elementId,
                                   @NotNull(message = "Choisissez la nature") UUID natureId, UUID sourceId,
                                   @NotNull(message = "Indiquez le montant") @PositiveOrZero Long montant,
                                   @Size(max = 1000) String justification) {
}
