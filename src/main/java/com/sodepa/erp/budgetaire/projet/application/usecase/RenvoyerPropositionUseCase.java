package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.RenvoyerPropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Renvoie une proposition à son auteur (US-BUD-508). */
@Service
@RequiredArgsConstructor
public class RenvoyerPropositionUseCase implements UseCase<RenvoyerPropositionInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(RenvoyerPropositionInput input) {
        return adapter.renvoyerProposition(input);
    }
}
