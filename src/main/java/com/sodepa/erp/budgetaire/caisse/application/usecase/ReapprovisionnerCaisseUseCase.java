package com.sodepa.erp.budgetaire.caisse.application.usecase;

import com.sodepa.erp.budgetaire.caisse.application.inputs.ReapprovisionnerInput;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Engage un réapprovisionnement de la caisse B (US-BUD-222). */
@Service
@RequiredArgsConstructor
public class ReapprovisionnerCaisseUseCase implements UseCase<ReapprovisionnerInput, EngagementDetailOutput> {

    private final CaisseBAdapter adapter;

    @Override
    public EngagementDetailOutput execute(ReapprovisionnerInput input) {
        return adapter.reapprovisionner(input);
    }
}
