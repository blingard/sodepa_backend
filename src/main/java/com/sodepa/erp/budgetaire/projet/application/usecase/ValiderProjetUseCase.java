package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ValidationProjetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Valide le projet en interne et charge les lignes du budget (US-BUD-512). */
@Service
@RequiredArgsConstructor
public class ValiderProjetUseCase implements UseCase<ProjetInput, ProjetBudgetOutput> {

    private final ValidationProjetAdapter adapter;

    @Override
    public ProjetBudgetOutput execute(ProjetInput input) {
        return adapter.validerProjet(input);
    }
}
