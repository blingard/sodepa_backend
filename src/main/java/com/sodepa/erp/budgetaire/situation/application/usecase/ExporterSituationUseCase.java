package com.sodepa.erp.budgetaire.situation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.situation.application.inputs.ExporterSituationInput;
import com.sodepa.erp.budgetaire.situation.infrastructure.adapter.SituationBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte la situation affichée en Excel ou en PDF (US-BUD-224). */
@Service
@RequiredArgsConstructor
public class ExporterSituationUseCase implements UseCase<ExporterSituationInput, FichierExport> {

    private final SituationBudgetaireAdapter adapter;

    @Override
    public FichierExport execute(ExporterSituationInput input) {
        return adapter.exporter(input);
    }
}
