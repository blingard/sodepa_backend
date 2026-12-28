package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Retire une demande de visa par son auteur. */
@Service
@RequiredArgsConstructor
public class AbandonnerVisaUseCase implements UseCase<DecisionVisaInput, VisaOutput> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public VisaOutput execute(DecisionVisaInput input) {
        return adapter.abandonner(input);
    }
}
