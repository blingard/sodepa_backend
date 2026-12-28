package com.sodepa.erp.budgetaire.projet.presentation.requests;

import com.sodepa.erp.budgetaire.projet.application.inputs.CompleterAnnexeInput;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Corps de la requête. */
public record CompleterAnnexeRequest(@NotNull(message = "Indiquez les rangées du plan") @Size(max = 200)
                                     List<CompleterAnnexeInput.RangeeSaisie> rangees) {
}
