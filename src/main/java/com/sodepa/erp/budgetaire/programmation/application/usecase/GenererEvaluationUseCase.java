package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.outputs.EvaluationOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Génère le rapport d'évaluation, pré-rempli (US-BUD-504). */
@Service
@RequiredArgsConstructor
public class GenererEvaluationUseCase implements UseCase<Integer, EvaluationOutput> {

    private final EvaluationAdapter adapter;

    @Override
    public EvaluationOutput execute(Integer input) {
        return adapter.genererEvaluation(input);
    }
}
