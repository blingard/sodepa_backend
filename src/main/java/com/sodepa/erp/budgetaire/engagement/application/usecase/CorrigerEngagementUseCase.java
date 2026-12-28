package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.CorrigerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Corrige l'objet ou le bénéficiaire d'un bon établi. */
@Service
@RequiredArgsConstructor
public class CorrigerEngagementUseCase implements UseCase<CorrigerEngagementInput, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(CorrigerEngagementInput input) {
        return adapter.corriger(input);
    }
}
