package com.sodepa.erp.budgetaire.reallocation.application.usecase;

import com.sodepa.erp.budgetaire.reallocation.application.outputs.BudgetRectifieOutput;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.VersionsBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste les versions d'un budget (US-BUD-307). */
@Service
@RequiredArgsConstructor
public class ListerVersionsRectifieesUseCase implements UseCase<Integer, List<BudgetRectifieOutput>> {

    private final VersionsBudgetAdapter adapter;

    @Override
    public List<BudgetRectifieOutput> execute(Integer input) {
        return adapter.listerVersions(input);
    }
}
