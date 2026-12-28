package com.sodepa.erp.budgetaire.situation.application.usecase;

import com.sodepa.erp.budgetaire.situation.application.inputs.SituationInput;
import com.sodepa.erp.budgetaire.situation.application.outputs.SituationOutput;
import com.sodepa.erp.budgetaire.situation.infrastructure.adapter.SituationBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte la situation d'un exercice par axe (US-BUD-110, US-BUD-224). */
@Service
@RequiredArgsConstructor
public class ConsulterSituationUseCase implements UseCase<SituationInput, SituationOutput> {

    private final SituationBudgetaireAdapter adapter;

    @Override
    public SituationOutput execute(SituationInput input) {
        return adapter.consulter(input);
    }
}
