package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.RapprochementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.RapprochementMensuelAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** État de rapprochement du mois (US-BUD-402). */
@Service
@RequiredArgsConstructor
public class ConsulterRapprochementUseCase implements UseCase<RapprochementInput, RapprochementOutput> {

    private final RapprochementMensuelAdapter adapter;

    @Override
    public RapprochementOutput execute(RapprochementInput input) {
        return adapter.consulterRapprochement(input);
    }
}
