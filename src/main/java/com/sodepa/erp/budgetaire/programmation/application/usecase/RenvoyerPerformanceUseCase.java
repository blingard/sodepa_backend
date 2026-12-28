package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RenvoyerDossierInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Renvoie un projet de performance au chef de programme (US-BUD-506). */
@Service
@RequiredArgsConstructor
public class RenvoyerPerformanceUseCase implements UseCase<RenvoyerDossierInput, PerformanceOutput> {

    private final PerformanceAdapter adapter;

    @Override
    public PerformanceOutput execute(RenvoyerDossierInput input) {
        return adapter.renvoyerPerformance(input);
    }
}
