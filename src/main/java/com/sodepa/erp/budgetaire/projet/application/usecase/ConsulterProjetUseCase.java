package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte un projet de budget (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ConsulterProjetUseCase implements UseCase<ProjetInput, ProjetBudgetOutput> {

    private final LectureProjet adapter;

    @Override
    public ProjetBudgetOutput execute(ProjetInput input) {
        return adapter.consulterProjet(input);
    }
}
