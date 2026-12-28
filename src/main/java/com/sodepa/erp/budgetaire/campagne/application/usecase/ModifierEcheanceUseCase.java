package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.ModifierEcheanceInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Déplace une échéance et les suivantes (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class ModifierEcheanceUseCase implements UseCase<ModifierEcheanceInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(ModifierEcheanceInput input) {
        return adapter.modifierEcheance(input);
    }
}
