package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.DemanderReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet une demande de réallocation (US-BUD-301). */
@Service
@RequiredArgsConstructor
public class DemanderReallocationUseCase implements UseCase<DemanderReallocationInput, ReallocationDetailOutput> {

    private final DemandeReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(DemanderReallocationInput input) {
        return adapter.demander(input);
    }
}
