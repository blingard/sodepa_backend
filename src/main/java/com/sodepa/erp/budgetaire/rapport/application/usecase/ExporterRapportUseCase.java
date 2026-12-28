package com.sodepa.erp.budgetaire.rapport.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ExporterRapportInput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rapport en Excel ou en PDF (US-BUD-404). */
@Service
@RequiredArgsConstructor
public class ExporterRapportUseCase implements UseCase<ExporterRapportInput, FichierExport> {

    private final RapportAdapter adapter;

    @Override
    public FichierExport execute(ExporterRapportInput input) {
        return adapter.exporterRapport(input);
    }
}
