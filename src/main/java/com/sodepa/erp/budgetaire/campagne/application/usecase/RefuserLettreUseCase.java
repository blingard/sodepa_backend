package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rend la lettre-circulaire à la DPD (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class RefuserLettreUseCase implements UseCase<MotifCampagneInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(MotifCampagneInput input) {
        return adapter.refuserLettre(input);
    }
}
