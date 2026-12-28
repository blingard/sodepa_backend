package com.sodepa.erp.budgetaire.etat.application.usecase;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte les anomalies en Excel ou en PDF, avec les filtres de l'écran (CT-BUD-08). */
@Service
@RequiredArgsConstructor
public class ExporterAnomaliesUseCase implements UseCase<ExporterListeInput<ListerAnomaliesInput>, FichierExport> {

    private final EtatsDepensesAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<ListerAnomaliesInput> input) {
        return adapter.exporterAnomalies(input);
    }
}
