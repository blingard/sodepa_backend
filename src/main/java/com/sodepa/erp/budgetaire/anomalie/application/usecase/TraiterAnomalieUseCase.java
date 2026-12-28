package com.sodepa.erp.budgetaire.anomalie.application.usecase;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.TraiterAnomalieInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Clôt une anomalie régularisée. */
@Service
@RequiredArgsConstructor
public class TraiterAnomalieUseCase implements UseCase<TraiterAnomalieInput, AnomalieOutput> {

    private final AnomalieAdapter adapter;

    @Override
    public AnomalieOutput execute(TraiterAnomalieInput input) {
        return adapter.traiter(input);
    }
}
