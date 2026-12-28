package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Annule un bon et rend son crédit (US-BUD-213). */
@Service
@RequiredArgsConstructor
public class AnnulerEngagementUseCase implements UseCase<MotifEngagementInput, EngagementDetailOutput> {

    private final AnnulationEngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(MotifEngagementInput input) {
        return adapter.annuler(input);
    }
}
