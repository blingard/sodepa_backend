package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Montants rendus au disponible, ligne par ligne. */
public record ReduireEngagementRequest(@NotEmpty(message = "Indiquez le montant à rendre") @Valid
                                       List<ImputationRequest> imputations,
                                       @NotBlank(message = "Indiquez le motif") @Size(max = 1000) String motif) {
}
