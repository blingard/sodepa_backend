package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Porte la demande au comité ou au DG avec l'avis de la DAF (US-BUD-304). */
@Service
@RequiredArgsConstructor
public class ProposerReallocationUseCase implements UseCase<TexteReallocationInput, ReallocationDetailOutput> {

    private final AnalyseReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(TexteReallocationInput input) {
        return adapter.proposer(input);
    }
}
