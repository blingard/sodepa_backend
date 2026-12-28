package com.sodepa.erp.budgetaire.ecart.application.usecase;

import com.sodepa.erp.budgetaire.ecart.application.inputs.ListerEcartsInput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartsDuMoisOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Écarts d'un mois à expliquer (US-BUD-403). */
@Service
@RequiredArgsConstructor
public class ListerEcartsUseCase implements UseCase<ListerEcartsInput, EcartsDuMoisOutput> {

    private final EcartAdapter adapter;

    @Override
    public EcartsDuMoisOutput execute(ListerEcartsInput input) {
        return adapter.listerEcarts(input);
    }
}
