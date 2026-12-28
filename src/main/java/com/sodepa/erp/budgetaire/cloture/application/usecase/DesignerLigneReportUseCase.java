package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.DesignerLigneInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Désigne la ligne qui reprend un report (US-BUD-408). */
@Service
@RequiredArgsConstructor
public class DesignerLigneReportUseCase implements UseCase<DesignerLigneInput, ReportOutput> {

    private final ReportAdapter adapter;

    @Override
    public ReportOutput execute(DesignerLigneInput input) {
        return adapter.designerLigne(input);
    }
}
