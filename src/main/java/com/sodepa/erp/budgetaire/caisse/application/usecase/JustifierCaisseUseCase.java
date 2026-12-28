package com.sodepa.erp.budgetaire.caisse.application.usecase;

import com.sodepa.erp.budgetaire.caisse.application.inputs.JustifierInput;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Impute les dépenses de la caisse B sur leurs lignes (US-BUD-222). */
@Service
@RequiredArgsConstructor
public class JustifierCaisseUseCase implements UseCase<JustifierInput, LiquidationOutput> {

    private final CaisseBAdapter adapter;

    @Override
    public LiquidationOutput execute(JustifierInput input) {
        return adapter.justifier(input);
    }
}
