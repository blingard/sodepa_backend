package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet un projet de performance au groupe de travail (US-BUD-506). */
@Service
@RequiredArgsConstructor
public class SoumettrePerformanceUseCase implements UseCase<DossierProgrammeInput, PerformanceOutput> {

    private final PerformanceAdapter adapter;

    @Override
    public PerformanceOutput execute(DossierProgrammeInput input) {
        return adapter.soumettrePerformance(input);
    }
}
