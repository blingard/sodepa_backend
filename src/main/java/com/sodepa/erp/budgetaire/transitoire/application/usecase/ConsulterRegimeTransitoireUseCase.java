package com.sodepa.erp.budgetaire.transitoire.application.usecase;

import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend le régime transitoire d'un exercice et les plafonds de ses lignes. */
@Service
@RequiredArgsConstructor
public class ConsulterRegimeTransitoireUseCase implements UseCase<Integer, RegimeTransitoireOutput> {

    private final RegimeTransitoireAdapter adapter;

    @Override
    public RegimeTransitoireOutput execute(Integer input) {
        return adapter.consulter(input);
    }
}
