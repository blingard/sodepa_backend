package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.FixerPlafondInput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ArbitrageAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Fixe ou retire un plafond (US-BUD-511). */
@Service
@RequiredArgsConstructor
public class FixerPlafondUseCase implements UseCase<FixerPlafondInput, Void> {

    private final ArbitrageAdapter adapter;

    @Override
    public Void execute(FixerPlafondInput input) {
        adapter.fixerPlafond(input);
        return null;
    }
}
