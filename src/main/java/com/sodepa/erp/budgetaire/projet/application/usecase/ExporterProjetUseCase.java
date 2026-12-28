package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte un projet de budget (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ExporterProjetUseCase implements UseCase<ExporterProjetInput, FichierExport> {

    private final LectureProjet adapter;

    @Override
    public FichierExport execute(ExporterProjetInput input) {
        return adapter.exporterProjet(input);
    }
}
