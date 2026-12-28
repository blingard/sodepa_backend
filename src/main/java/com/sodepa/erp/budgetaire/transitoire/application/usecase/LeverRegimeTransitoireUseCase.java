package com.sodepa.erp.budgetaire.transitoire.application.usecase;

import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Lève le régime transitoire d'un exercice. */
@Service
@RequiredArgsConstructor
public class LeverRegimeTransitoireUseCase implements UseCase<Integer, RegimeTransitoireOutput> {

    private final RegimeTransitoireAdapter adapter;

    @Override
    public RegimeTransitoireOutput execute(Integer input) {
        return adapter.lever(input);
    }
}
