package com.sodepa.erp.budgetaire.paie.application.usecase;

import com.sodepa.erp.budgetaire.paie.application.outputs.PaieMoisOutput;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Paies engagées d'un exercice. */
@Service
@RequiredArgsConstructor
public class ListerPaieUseCase implements UseCase<Integer, List<PaieMoisOutput>> {

    private final PaieBudgetaireAdapter adapter;

    @Override
    public List<PaieMoisOutput> execute(Integer input) {
        return adapter.lister(input);
    }
}
