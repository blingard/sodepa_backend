package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EngagementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Établit un bon d'engagement et engage ses lignes (US-BUD-203, 204, 212). */
@Service
@RequiredArgsConstructor
public class EtablirEngagementUseCase implements UseCase<EtablirEngagementInput, EngagementDetailOutput> {

    private final EngagementAdapter adapter;

    @Override
    public EngagementDetailOutput execute(EtablirEngagementInput input) {
        return adapter.etablir(input);
    }
}
