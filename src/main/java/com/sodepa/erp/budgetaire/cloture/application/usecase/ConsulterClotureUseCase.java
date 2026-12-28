package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Restes d'un exercice et avancement de sa clôture (US-BUD-407). */
@Service
@RequiredArgsConstructor
public class ConsulterClotureUseCase implements UseCase<Integer, ClotureOutput> {

    private final ClotureAdapter adapter;

    @Override
    public ClotureOutput execute(Integer input) {
        return adapter.etatCloture(input);
    }
}
