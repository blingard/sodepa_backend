package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.outputs.ParametreOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Tous les paramètres, avec leur valeur à une date. */
@Service
@RequiredArgsConstructor
public class ListerParametresUseCase implements UseCase<LocalDate, List<ParametreOutput>> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public List<ParametreOutput> execute(LocalDate input) {
        return adapter.lister(input);
    }
}
