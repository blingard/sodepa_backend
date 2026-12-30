package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.DeclarerSansObjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Déclare qu'un programme n'a rien à budgétiser (US-BUD-507). */
@Service
@RequiredArgsConstructor
public class DeclarerSansObjetUseCase implements UseCase<DeclarerSansObjetInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(DeclarerSansObjetInput input) {
        return adapter.declarerSansObjet(input);
    }
}
