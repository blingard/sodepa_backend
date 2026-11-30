package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.outputs.FicheParametreOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Un paramètre et son historique. */
@Service
@RequiredArgsConstructor
public class ConsulterParametreUseCase implements UseCase<String, FicheParametreOutput> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public FicheParametreOutput execute(String input) {
        return adapter.consulter(input);
    }
}
