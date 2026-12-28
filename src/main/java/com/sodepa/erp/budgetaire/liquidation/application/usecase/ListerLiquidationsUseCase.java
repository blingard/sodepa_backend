package com.sodepa.erp.budgetaire.liquidation.application.usecase;

import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les liquidations du périmètre. */
@Service
@RequiredArgsConstructor
public class ListerLiquidationsUseCase implements UseCase<ListerLiquidationsInput, PageRecord<LiquidationOutput>> {

    private final LiquidationAdapter adapter;

    @Override
    public PageRecord<LiquidationOutput> execute(ListerLiquidationsInput input) {
        return adapter.lister(input);
    }
}
