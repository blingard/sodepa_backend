package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.DonnerAvisInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre l'avis du comité (US-BUD-304). */
@Service
@RequiredArgsConstructor
public class DonnerAvisReallocationUseCase implements UseCase<DonnerAvisInput, ReallocationDetailOutput> {

    private final DecisionReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(DonnerAvisInput input) {
        return adapter.donnerAvis(input);
    }
}
