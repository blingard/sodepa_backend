package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ArbitrageAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Clôt les débats budgétaires (US-BUD-511). */
@Service
@RequiredArgsConstructor
public class CloreDebatsUseCase implements UseCase<ProjetInput, ProjetBudgetOutput> {

    private final ArbitrageAdapter adapter;

    @Override
    public ProjetBudgetOutput execute(ProjetInput input) {
        return adapter.cloreDebats(input);
    }
}
