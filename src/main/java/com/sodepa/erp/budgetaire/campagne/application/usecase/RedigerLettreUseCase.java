package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.RedigerLettreInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre la lettre-circulaire (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class RedigerLettreUseCase implements UseCase<RedigerLettreInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(RedigerLettreInput input) {
        return adapter.redigerLettre(input);
    }
}
