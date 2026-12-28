package com.sodepa.erp.budgetaire.liquidation.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ComplementInput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Établit le bon complémentaire d'une facture (US-BUD-215). */
@Service
@RequiredArgsConstructor
public class CompleterEngagementUseCase implements UseCase<ComplementInput, EngagementDetailOutput> {

    private final LiquidationAdapter adapter;

    @Override
    public EngagementDetailOutput execute(ComplementInput input) {
        return adapter.completer(input);
    }
}
