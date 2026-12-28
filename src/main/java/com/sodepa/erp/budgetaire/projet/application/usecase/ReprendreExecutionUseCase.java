package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.RepriseExecutionOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Repart de l'exécution de l'exercice en cours (US-BUD-509). */
@Service
@RequiredArgsConstructor
public class ReprendreExecutionUseCase implements UseCase<PropositionInput, RepriseExecutionOutput> {

    private final PropositionAdapter adapter;

    @Override
    public RepriseExecutionOutput execute(PropositionInput input) {
        return adapter.reprendreExecution(input);
    }
}
