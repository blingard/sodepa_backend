package com.sodepa.erp.budgetaire.liquidation.application.usecase;

import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liquide un bon d'engagement sur facture (US-BUD-214, 215). */
@Service
@RequiredArgsConstructor
public class LiquiderEngagementUseCase implements UseCase<LiquiderInput, LiquidationOutput> {

    private final LiquidationAdapter adapter;

    @Override
    public LiquidationOutput execute(LiquiderInput input) {
        return adapter.liquider(input);
    }
}
