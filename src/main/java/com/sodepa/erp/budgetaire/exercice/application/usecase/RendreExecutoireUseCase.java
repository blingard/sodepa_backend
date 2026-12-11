package com.sodepa.erp.budgetaire.exercice.application.usecase;

import com.sodepa.erp.budgetaire.exercice.application.inputs.RendreExecutoireInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.BudgetExecutoireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.DecisionExecutoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend le budget d'un exercice exécutoire et ouvre ses crédits (US-BUD-103). */
@Service
@RequiredArgsConstructor
public class RendreExecutoireUseCase implements UseCase<RendreExecutoireInput, BudgetExecutoireOutput> {

    private final DecisionExecutoireAdapter adapter;

    @Override
    public BudgetExecutoireOutput execute(RendreExecutoireInput input) {
        return adapter.rendreExecutoire(input);
    }
}
