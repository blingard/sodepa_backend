package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.ReduireEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Réduit un bon signé (US-BUD-213). */
@Service
@RequiredArgsConstructor
public class ReduireEngagementUseCase implements UseCase<ReduireEngagementInput, EngagementDetailOutput> {

    private final AnnulationEngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(ReduireEngagementInput input) {
        return adapter.reduire(input);
    }
}
