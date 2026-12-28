package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.MotifProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ValidationProjetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Refuse le projet, avec un motif (US-BUD-512). */
@Service
@RequiredArgsConstructor
public class RefuserProjetUseCase implements UseCase<MotifProjetInput, ProjetBudgetOutput> {

    private final ValidationProjetAdapter adapter;

    @Override
    public ProjetBudgetOutput execute(MotifProjetInput input) {
        return adapter.refuserProjet(input);
    }
}
