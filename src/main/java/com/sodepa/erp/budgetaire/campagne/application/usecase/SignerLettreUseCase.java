package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Signe et diffuse la lettre-circulaire (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class SignerLettreUseCase implements UseCase<Integer, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(Integer input) {
        return adapter.signerLettre(input);
    }
}
