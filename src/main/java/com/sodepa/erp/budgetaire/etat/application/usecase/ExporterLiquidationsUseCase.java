package com.sodepa.erp.budgetaire.etat.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte les liquidations en Excel ou en PDF, avec les filtres de l'écran (CT-BUD-08). */
@Service
@RequiredArgsConstructor
public class ExporterLiquidationsUseCase implements UseCase<ExporterListeInput<ListerLiquidationsInput>, FichierExport> {

    private final EtatsDepensesAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<ListerLiquidationsInput> input) {
        return adapter.exporterLiquidations(input);
    }
}
