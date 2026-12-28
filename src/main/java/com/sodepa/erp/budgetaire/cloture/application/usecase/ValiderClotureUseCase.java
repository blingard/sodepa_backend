package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Clôt l'exercice (US-BUD-407). */
@Service
@RequiredArgsConstructor
public class ValiderClotureUseCase implements UseCase<Integer, ClotureOutput> {

    private final ClotureAdapter adapter;

    @Override
    public ClotureOutput execute(Integer input) {
        return adapter.validerCloture(input);
    }
}
