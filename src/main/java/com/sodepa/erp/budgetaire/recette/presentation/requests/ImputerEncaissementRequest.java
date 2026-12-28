package com.sodepa.erp.budgetaire.recette.presentation.requests;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record ImputerEncaissementRequest(@NotNull(message = "Choisissez une ligne de produits") UUID ligneId) {
}
