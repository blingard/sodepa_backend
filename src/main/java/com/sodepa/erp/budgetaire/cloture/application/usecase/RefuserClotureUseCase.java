package com.sodepa.erp.budgetaire.cloture.application.usecase;

import com.sodepa.erp.budgetaire.cloture.application.inputs.RefuserClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Refuse la clôture demandée (US-BUD-407). */
@Service
@RequiredArgsConstructor
public class RefuserClotureUseCase implements UseCase<RefuserClotureInput, ClotureOutput> {

    private final ClotureAdapter adapter;

    @Override
    public ClotureOutput execute(RefuserClotureInput input) {
        return adapter.refuserCloture(input);
    }
}
