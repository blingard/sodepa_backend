package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import com.sodepa.erp.budgetaire.reallocation.application.PointAnalyse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Note technique et financière : synthèse et réponse à chaque point. */
public record AnalyserReallocationRequest(@NotBlank(message = "Rédigez la synthèse de la note") @Size(max = 4000) String synthese,
                                          @NotEmpty(message = "Répondez à chaque point de l'analyse")
                                          List<@Valid ReponseRequest> points) {

    public record ReponseRequest(@NotNull(message = "Indiquez le point") PointAnalyse point,
                                 @NotNull(message = "Répondez à chaque point") Boolean satisfait,
                                 @Size(max = 1000) String observation) {
    }
}
