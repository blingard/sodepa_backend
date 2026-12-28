package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.inputs.PrendreMesureInput;
import com.sodepa.erp.budgetaire.reallocation.application.outputs.ReallocationDetailOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.DecisionReallocationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Exécute une demande urgente avant tout avis (US-BUD-306). */
@Service
@RequiredArgsConstructor
public class PrendreMesureConservatoireUseCase implements UseCase<PrendreMesureInput, ReallocationDetailOutput> {

    private final DecisionReallocationAdapter adapter;

    @Override
    public ReallocationDetailOutput execute(PrendreMesureInput input) {
        return adapter.prendreMesure(input);
    }
}
