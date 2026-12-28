package com.sodepa.erp.budgetaire.paie.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Répartition de la paie du mois entre les lignes du budget. */
public record EngagerPaieRequest(@NotBlank(message = "Indiquez la référence des états de paie") @Size(max = 100)
                                 String reference,
                                 @NotEmpty(message = "Répartissez la paie sur les lignes du budget") @Valid
                                 List<ImputationRequest> lignes) {
}
