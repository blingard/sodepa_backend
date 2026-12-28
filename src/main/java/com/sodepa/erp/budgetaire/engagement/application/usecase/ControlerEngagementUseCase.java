package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.ControlerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Coche la liste de contrôle a priori (US-BUD-206). */
@Service
@RequiredArgsConstructor
public class ControlerEngagementUseCase implements UseCase<ControlerEngagementInput, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(ControlerEngagementInput input) {
        return adapter.controler(input);
    }
}
