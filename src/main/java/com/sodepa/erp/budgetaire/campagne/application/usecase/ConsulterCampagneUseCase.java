package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.CampagneAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte une campagne et son chronogramme (US-BUD-502). */
@Service
@RequiredArgsConstructor
public class ConsulterCampagneUseCase implements UseCase<Integer, CampagneOutput> {

    private final CampagneAdapter adapter;

    @Override
    public CampagneOutput execute(Integer input) {
        return adapter.consulterCampagne(input);
    }
}
