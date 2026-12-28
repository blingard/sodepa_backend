package com.sodepa.erp.budgetaire.programmation.presentation.requests;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Corps de la requête. */
public record RedigerPerformanceRequest(@Size(max = 4000) String strategie, @Size(max = 4000) String objectifs,
                                        @Size(max = 4000) String moyens,
                                        @NotNull(message = "Indiquez les activités du projet") @Size(max = 500)
                                        List<RedigerPerformanceInput.ActivitePerformanceSaisie> activites) {
}
