package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Propose de reporter des restes (US-BUD-408). */
@Service
@RequiredArgsConstructor
public class ProposerReportsUseCase implements UseCase<ProposerReportsInput, List<ReportOutput>> {

    private final ReportAdapter adapter;

    @Override
    public List<ReportOutput> execute(ProposerReportsInput input) {
        return adapter.proposerReports(input);
    }
}
