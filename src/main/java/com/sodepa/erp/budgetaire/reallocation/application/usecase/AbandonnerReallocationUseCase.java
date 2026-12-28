package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Retire une demande (US-BUD-301). */
@Service
@RequiredArgsConstructor
public class AbandonnerReallocationUseCase implements UseCase<TexteReallocationInput, ReallocationDetailOutput> {

    private final DemandeReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(TexteReallocationInput input) {
        return adapter.abandonner(input);
    }
}
