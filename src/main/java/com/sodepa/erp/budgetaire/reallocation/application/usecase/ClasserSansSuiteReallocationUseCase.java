package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.TexteReallocationInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.AnalyseReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Clôt une demande sans effet (US-BUD-302). */
@Service
@RequiredArgsConstructor
public class ClasserSansSuiteReallocationUseCase implements UseCase<TexteReallocationInput, ReallocationDetailOutput> {

    private final AnalyseReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(TexteReallocationInput input) {
        return adapter.classerSansSuite(input);
    }
}
