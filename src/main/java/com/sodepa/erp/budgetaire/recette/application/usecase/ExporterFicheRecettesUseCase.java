package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.FicheRecettesInput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.FicheRecettesAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte la fiche mensuelle des recettes (US-BUD-402). */
@Service
@RequiredArgsConstructor
public class ExporterFicheRecettesUseCase implements UseCase<ExporterListeInput<FicheRecettesInput>, FichierExport> {

    private final FicheRecettesAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<FicheRecettesInput> input) {
        return adapter.exporterFiche(input);
    }
}
