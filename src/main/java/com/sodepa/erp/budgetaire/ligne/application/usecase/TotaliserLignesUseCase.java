package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Totaux par section des lignes d'un exercice, avec les filtres de la liste. */
@Service
@RequiredArgsConstructor
public class TotaliserLignesUseCase implements UseCase<ListerLignesInput, List<TotalSectionOutput>> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public List<TotalSectionOutput> execute(ListerLignesInput input) {
        return adapter.totaliser(input);
    }
}
