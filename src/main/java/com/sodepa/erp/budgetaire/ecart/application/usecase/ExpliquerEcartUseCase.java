package com.sodepa.erp.budgetaire.ecart.application.usecase;

import com.sodepa.erp.budgetaire.ecart.application.inputs.ExpliquerEcartInput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Donne la cause d'un écart (US-BUD-403). */
@Service
@RequiredArgsConstructor
public class ExpliquerEcartUseCase implements UseCase<ExpliquerEcartInput, EcartOutput> {

    private final EcartAdapter adapter;

    @Override
    public EcartOutput execute(ExpliquerEcartInput input) {
        return adapter.expliquer(input);
    }
}
