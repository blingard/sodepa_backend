package com.sodepa.erp.budgetaire.programmation.presentation.requests;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerEvaluationInput;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Corps de la requête. */
public record RedigerEvaluationRequest(@Size(max = 8000) String synthese, @Size(max = 200) List<RedigerEvaluationInput.Analyse> analyses) {
}
