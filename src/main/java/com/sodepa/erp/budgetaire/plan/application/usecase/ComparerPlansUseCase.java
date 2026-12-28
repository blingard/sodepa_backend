package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.inputs.ComparerPlansInput;
import com.sodepa.erp.budgetaire.plan.application.outputs.ComparaisonPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Différences entre deux versions du plan, ou avec la nomenclature du jour. */
@Service
@RequiredArgsConstructor
public class ComparerPlansUseCase implements UseCase<ComparerPlansInput, ComparaisonPlanOutput> {

    private final HistoriquePlansAdapter adapter;

    @Override
    public ComparaisonPlanOutput execute(ComparerPlansInput input) {
        return adapter.comparer(input);
    }
}
