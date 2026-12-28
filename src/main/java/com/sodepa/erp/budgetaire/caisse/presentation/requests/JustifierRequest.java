package com.sodepa.erp.budgetaire.caisse.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record JustifierRequest(@NotBlank(message = "Indiquez la référence de l'état de justification") @Size(max = 100)
                               String reference,
                               @NotEmpty(message = "Répartissez les dépenses sur leurs lignes") @Valid
                               List<ImputationRequest> depenses) {
}
