package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Part d'un marché prévue sur un exercice suivant. */
public record RepriseRequest(@NotNull(message = "Indiquez l'année") Integer annee,
                             @NotNull(message = "Indiquez le montant") @Positive(message = "Le montant est positif") Long montant) {
}
