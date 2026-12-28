package com.sodepa.erp.budgetaire.campagne.presentation.requests;

import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Corps de la requête. */
public record PreparerGroupeRequest(@NotEmpty(message = "Désignez les membres du groupe") @Size(max = 60)
                                    List<PreparerGroupeInput.Membre> membres) {
}
