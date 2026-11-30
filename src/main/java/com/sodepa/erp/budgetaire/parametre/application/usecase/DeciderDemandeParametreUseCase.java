package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Tranche une demande portant sur un paramètre. */
@Service
@RequiredArgsConstructor
public class DeciderDemandeParametreUseCase implements UseCase<DeciderDemandeInput, Void> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public Void execute(DeciderDemandeInput input) {
        adapter.decider(input);
        return null;
    }
}
