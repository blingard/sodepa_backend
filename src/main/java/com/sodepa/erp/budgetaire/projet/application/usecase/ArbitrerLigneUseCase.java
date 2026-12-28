package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ArbitrerInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ArbitrageAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Arbitre une ligne (US-BUD-511). */
@Service
@RequiredArgsConstructor
public class ArbitrerLigneUseCase implements UseCase<ArbitrerInput, LigneProjetDetailOutput> {

    private final ArbitrageAdapter adapter;

    @Override
    public LigneProjetDetailOutput execute(ArbitrerInput input) {
        return adapter.arbitrer(input);
    }
}
