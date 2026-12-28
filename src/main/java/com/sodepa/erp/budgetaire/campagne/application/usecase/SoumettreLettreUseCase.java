package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Présente la lettre-circulaire à la signature du DG (US-BUD-501). */
@Service
@RequiredArgsConstructor
public class SoumettreLettreUseCase implements UseCase<Integer, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(Integer input) {
        return adapter.soumettreLettre(input);
    }
}
