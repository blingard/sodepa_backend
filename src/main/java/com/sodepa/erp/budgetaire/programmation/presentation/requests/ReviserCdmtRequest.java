package com.sodepa.erp.budgetaire.programmation.presentation.requests;

import com.sodepa.erp.budgetaire.programmation.application.inputs.ReviserCdmtInput;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Corps de la requête. */
public record ReviserCdmtRequest(@NotNull(message = "Indiquez les activités du CDMT") @Size(max = 500)
                                 List<ReviserCdmtInput.ActiviteCdmtSaisie> activites) {
}
