package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.inputs.EtapeInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Rouvre une étape marquée faite par erreur (US-BUD-502). */
@Service
@RequiredArgsConstructor
public class RouvrirEtapeUseCase implements UseCase<EtapeInput, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(EtapeInput input) {
        return adapter.rouvrirEtape(input);
    }
}
