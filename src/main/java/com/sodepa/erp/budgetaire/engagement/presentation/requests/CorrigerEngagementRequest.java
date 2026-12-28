package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CorrigerEngagementRequest(@NotBlank(message = "Indiquez l'objet") @Size(max = 500) String objet,
                                        @NotBlank(message = "Indiquez le bénéficiaire") @Size(max = 255)
                                        String beneficiaire, UUID fournisseurId) {
}
