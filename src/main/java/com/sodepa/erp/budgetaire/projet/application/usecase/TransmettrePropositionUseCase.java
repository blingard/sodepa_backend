package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Transmet une proposition au groupe de travail (US-BUD-508). */
@Service
@RequiredArgsConstructor
public class TransmettrePropositionUseCase implements UseCase<PropositionInput, PropositionBudgetOutput> {

    private final PropositionAdapter adapter;

    @Override
    public PropositionBudgetOutput execute(PropositionInput input) {
        return adapter.transmettreProposition(input);
    }
}
