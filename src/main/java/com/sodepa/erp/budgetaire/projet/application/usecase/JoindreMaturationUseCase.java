package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.JoindreMaturationInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Joint un élément de maturation (US-BUD-508). */
@Service
@RequiredArgsConstructor
public class JoindreMaturationUseCase implements UseCase<JoindreMaturationInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(JoindreMaturationInput input) {
        return adapter.joindreMaturation(input);
    }
}
