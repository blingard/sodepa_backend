package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Valide ou rejette l'import d'un budget (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class DeciderImportBudgetUseCase implements UseCase<DeciderDemandeInput, Void> {

    private final ImportBudgetAdapter adapter;

    @Override
    public Void execute(DeciderDemandeInput input) {
        adapter.decider(input);
        return null;
    }
}
