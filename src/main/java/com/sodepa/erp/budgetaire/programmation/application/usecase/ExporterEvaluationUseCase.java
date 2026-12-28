package com.sodepa.erp.budgetaire.programmation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.programmation.application.inputs.ExporterCampagneInput;
import com.sodepa.erp.budgetaire.programmation.infrastructure.adapter.EvaluationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte le rapport d'évaluation (US-BUD-504). */
@Service
@RequiredArgsConstructor
public class ExporterEvaluationUseCase implements UseCase<ExporterCampagneInput, FichierExport> {

    private final EvaluationAdapter adapter;

    @Override
    public FichierExport execute(ExporterCampagneInput input) {
        return adapter.exporterEvaluation(input);
    }
}
