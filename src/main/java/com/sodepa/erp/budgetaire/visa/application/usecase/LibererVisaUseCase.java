package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend le crédit mis de côté (US-BUD-202). */
@Service
@RequiredArgsConstructor
public class LibererVisaUseCase implements UseCase<DecisionVisaInput, VisaOutput> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public VisaOutput execute(DecisionVisaInput input) {
        return adapter.liberer(input);
    }
}
