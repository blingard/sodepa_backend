package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.OuvrirCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Ouvre la campagne d'un exercice (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class OuvrirCampagneUseCase implements UseCase<OuvrirCampagneInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(OuvrirCampagneInput input) {
        return adapter.ouvrirCampagne(input);
    }
}
