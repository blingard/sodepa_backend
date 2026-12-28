package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.CompleterReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DemandeReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Répond à un complément demandé (US-BUD-304). */
@Service
@RequiredArgsConstructor
public class CompleterReallocationUseCase implements UseCase<CompleterReallocationInput, ReallocationDetailOutput> {

    private final DemandeReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(CompleterReallocationInput input) {
        return adapter.completer(input);
    }
}
