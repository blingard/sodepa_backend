package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.DeciderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la décision du DG (US-BUD-305). */
@Service
@RequiredArgsConstructor
public class DeciderReallocationUseCase implements UseCase<DeciderReallocationInput, ReallocationDetailOutput> {

    private final DecisionReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(DeciderReallocationInput input) {
        return adapter.decider(input);
    }
}
