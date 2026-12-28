package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Télécharge le modèle d'import du budget (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class TelechargerModeleBudgetUseCase implements UseCase<Void, FichierExport> {

    private final ImportBudgetAdapter adapter;

    @Override
    public FichierExport execute(Void input) {
        return adapter.modele();
    }
}
