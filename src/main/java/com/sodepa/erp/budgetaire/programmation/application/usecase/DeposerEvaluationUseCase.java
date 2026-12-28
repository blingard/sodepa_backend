package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Dépose le rapport d'évaluation (US-BUD-504). */
@Service
@RequiredArgsConstructor
public class DeposerEvaluationUseCase implements UseCase<Integer, EvaluationOutput> {

    private final EvaluationAdapter adapter;

    @Override
    public EvaluationOutput execute(Integer input) {
        return adapter.deposerEvaluation(input);
    }
}
