package com.sodepa.erp.budgetaire.projet.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Corps de la requête. */
public record ArbitrerRequest(@NotNull(message = "Indiquez le montant") @PositiveOrZero Long montant,
                              @NotBlank(message = "Expliquez l'arbitrage") @Size(max = 1000) String commentaire) {
}
