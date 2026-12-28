package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.DeposerLivrableInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Dépose le livrable d'une étape (US-BUD-502). */
@Service
@RequiredArgsConstructor
public class DeposerLivrableUseCase implements UseCase<DeposerLivrableInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(DeposerLivrableInput input) {
        return adapter.deposerLivrable(input);
    }
}
