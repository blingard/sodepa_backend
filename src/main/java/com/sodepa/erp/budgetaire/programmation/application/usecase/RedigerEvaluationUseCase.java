package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerEvaluationInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre les analyses du rapport d'évaluation (US-BUD-504). */
@Service
@RequiredArgsConstructor
public class RedigerEvaluationUseCase implements UseCase<RedigerEvaluationInput, EvaluationOutput> {

    private final EvaluationAdapter adapter;

    @Override
    public EvaluationOutput execute(RedigerEvaluationInput input) {
        return adapter.redigerEvaluation(input);
    }
}
