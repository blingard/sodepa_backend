package com.sodepa.erp.budgetaire.caisse.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ReapprovisionnerRequest(@NotBlank(message = "Indiquez la référence de la demande") @Size(max = 100)
                                      String reference,
                                      @NotBlank(message = "Indiquez le régisseur") @Size(max = 255) String beneficiaire,
                                      @NotEmpty(message = "Choisissez la ligne de la caisse") @Valid
                                      List<ImputationRequest> imputations) {
}
