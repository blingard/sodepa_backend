package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.ListerRestesInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ResteOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Une page des restes d'un exercice (US-BUD-407). */
@Service
@RequiredArgsConstructor
public class ListerRestesUseCase implements UseCase<ListerRestesInput, PageRecord<ResteOutput>> {

    private final ClotureAdapter adapter;

    @Override
    public PageRecord<ResteOutput> execute(ListerRestesInput input) {
        return adapter.listerRestes(input);
    }
}
