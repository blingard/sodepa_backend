package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.DeciderReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Décide des reports proposés (US-BUD-408). */
@Service
@RequiredArgsConstructor
public class DeciderReportsUseCase implements UseCase<DeciderReportsInput, List<ReportOutput>> {

    private final ReportAdapter adapter;

    @Override
    public List<ReportOutput> execute(DeciderReportsInput input) {
        return adapter.deciderReports(input);
    }
}
