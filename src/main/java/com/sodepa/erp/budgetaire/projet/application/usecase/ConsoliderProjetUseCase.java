package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ConsolidationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consolide les propositions (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ConsoliderProjetUseCase implements UseCase<Integer, ProjetBudgetOutput> {

    private final ConsolidationAdapter adapter;

    @Override
    public ProjetBudgetOutput execute(Integer input) {
        return adapter.consoliderProjet(input);
    }
}
