package com.sodepa.erp.budgetaire.visa.presentation.requests;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.UsageVehicule;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Demande de visa de TDR ou d'une fiche d'entretien. */
public record DemanderVisaRequest(
        @NotNull(message = "Choisissez le type de dépense") TypeDepense typeDepense,
        @NotBlank(message = "La référence de la pièce est obligatoire") @Size(max = 100) String referencePiece,
        @NotBlank(message = "L'objet est obligatoire") @Size(max = 500) String objet,
        UsageVehicule usageVehicule,
        @NotEmpty(message = "Imputez la dépense sur au moins une ligne") List<@Valid ImputationRequest> imputations) {
}
