package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Annule un bon de commande expiré (US-BUD-213). */
@Service
@RequiredArgsConstructor
public class AnnulerBonCommandeUseCase implements UseCase<MotifEngagementInput, BonCommandeOutput> {

    private final BonCommandeAdapter adapter;

    @Override
    public BonCommandeOutput execute(MotifEngagementInput input) {
        return adapter.annuler(input);
    }
}
