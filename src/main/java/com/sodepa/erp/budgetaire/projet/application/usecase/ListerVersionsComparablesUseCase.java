package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.outputs.VersionBudgetaireOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ComparaisonAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste les versions comparables d'un budget (US-BUD-513). */
@Service
@RequiredArgsConstructor
public class ListerVersionsComparablesUseCase implements UseCase<Integer, List<VersionBudgetaireOutput>> {

    private final ComparaisonAdapter adapter;

    @Override
    public List<VersionBudgetaireOutput> execute(Integer input) {
        return adapter.listerVersions(input);
    }
}
