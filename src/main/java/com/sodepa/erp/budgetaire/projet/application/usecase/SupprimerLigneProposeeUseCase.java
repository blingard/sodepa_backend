package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.LignePropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Supprime une ligne proposée (US-BUD-508). */
@Service
@RequiredArgsConstructor
public class SupprimerLigneProposeeUseCase implements UseCase<LignePropositionInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(LignePropositionInput input) {
        return adapter.supprimerLigne(input);
    }
}
