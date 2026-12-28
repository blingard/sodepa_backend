package com.sodepa.erp.budgetaire.cloture.application.inputs;

import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record ProposerReportsInput(Integer annee, List<ResteAReporter> restes) {

    public record ResteAReporter(@NotNull(message = "Indiquez le bon") UUID engagementId,
                                 @NotNull(message = "Indiquez ce qui est reporté") NatureReport nature) {
    }
}
