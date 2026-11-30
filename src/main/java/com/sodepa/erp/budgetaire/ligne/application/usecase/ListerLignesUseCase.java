package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Lignes d'un exercice, avec leurs montants. */
@Service
@RequiredArgsConstructor
public class ListerLignesUseCase implements UseCase<ListerLignesInput, PageRecord<LigneBudgetaireOutput>> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public PageRecord<LigneBudgetaireOutput> execute(ListerLignesInput input) {
        return adapter.lister(input);
    }
}
