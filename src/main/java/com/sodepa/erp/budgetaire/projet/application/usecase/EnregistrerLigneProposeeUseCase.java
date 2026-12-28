package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProposeeInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Ajoute ou modifie une ligne proposée (US-BUD-507, US-BUD-508). */
@Service
@RequiredArgsConstructor
public class EnregistrerLigneProposeeUseCase implements UseCase<LigneProposeeInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(LigneProposeeInput input) {
        return adapter.enregistrerLigne(input);
    }
}
