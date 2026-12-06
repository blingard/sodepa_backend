package com.sodepa.erp.budgetaire.execution.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.execution.application.inputs.ExporterHistoriqueInput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Historique complet d'une ligne en Excel ou en PDF (US-BUD-114). */
@Service
@RequiredArgsConstructor
public class ExporterHistoriqueLigneUseCase implements UseCase<ExporterHistoriqueInput, FichierExport> {

    private final HistoriqueLigneAdapter adapter;

    @Override
    public FichierExport execute(ExporterHistoriqueInput input) {
        return adapter.exporterHistorique(input);
    }
}
