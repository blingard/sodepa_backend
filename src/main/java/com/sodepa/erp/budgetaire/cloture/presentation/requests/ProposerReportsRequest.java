package com.sodepa.erp.budgetaire.cloture.presentation.requests;

import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput.ResteAReporter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Restes à reporter, cent au plus par envoi. */
public record ProposerReportsRequest(@NotEmpty(message = "Choisissez au moins un reste") @Size(max = 100)
                                     List<@Valid ResteAReporter> restes) {
}
