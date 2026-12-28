package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.programmation.application.inputs.RedigerPerformanceInput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.PerformanceOutput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.PerformanceAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre le projet de performance d'un programme (US-BUD-506). */
@Service
@RequiredArgsConstructor
public class RedigerPerformanceUseCase implements UseCase<RedigerPerformanceInput, PerformanceOutput> {

    private final PerformanceAdapter adapter;

    @Override
    public PerformanceOutput execute(RedigerPerformanceInput input) {
        return adapter.redigerPerformance(input);
    }
}
