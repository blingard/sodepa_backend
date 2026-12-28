package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.ActeReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ActesReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la résolution du CA (US-BUD-305). */
@Service
@RequiredArgsConstructor
public class EnregistrerResolutionReallocationUseCase implements UseCase<ActeReallocationInput, ReallocationDetailOutput> {

    private final ActesReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(ActeReallocationInput input) {
        return adapter.enregistrerResolution(input);
    }
}
