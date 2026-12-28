package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.RapprochementInput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.RapprochementMensuelAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exporte l'état de rapprochement (US-BUD-402). */
@Service
@RequiredArgsConstructor
public class ExporterRapprochementUseCase implements UseCase<ExporterListeInput<RapprochementInput>, FichierExport> {

    private final RapprochementMensuelAdapter adapter;

    @Override
    public FichierExport execute(ExporterListeInput<RapprochementInput> input) {
        return adapter.exporterRapprochement(input);
    }
}
