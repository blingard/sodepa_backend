package com.sodepa.erp.budgetaire.cloture.presentation.requests;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record DesignerLigneRequest(@NotNull(message = "Indiquez la ligne d'origine") UUID ligneSourceId,
                                   @NotNull(message = "Indiquez la ligne qui la reprend") UUID ligneCibleId) {
}
