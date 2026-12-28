package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.AnalyserReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la note technique et financière (US-BUD-302). */
@Service
@RequiredArgsConstructor
public class AnalyserReallocationUseCase implements UseCase<AnalyserReallocationInput, ReallocationDetailOutput> {

    private final AnalyseReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(AnalyserReallocationInput input) {
        return adapter.analyser(input);
    }
}
