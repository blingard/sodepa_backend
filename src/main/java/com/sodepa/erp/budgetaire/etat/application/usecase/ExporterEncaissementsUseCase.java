package com.sodepa.erp.budgetaire.etat.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.etat.infrastructure.adapter.EtatsDepensesAdapter;
import com.sodepa.erp.budgetaire.recette.application.inputs.ListerEncaissementsInput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte la liste des encaissements (US-BUD-401). */
@Service
@RequiredArgsConstructor
public class ExporterEncaissementsUseCase implements UseCase<ExporterListeInput<ListerEncaissementsInput>, FichierExport> {

    private final EtatsDepensesAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<ListerEncaissementsInput> input) {
        return adapter.exporterEncaissements(input);
    }
}
