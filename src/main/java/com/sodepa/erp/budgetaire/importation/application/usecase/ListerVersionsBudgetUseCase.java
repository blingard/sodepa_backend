package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.importation.application.inputs.ListerVersionsBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.outputs.VersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Versions importées d'un exercice (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class ListerVersionsBudgetUseCase implements UseCase<ListerVersionsBudgetInput, PageRecord<VersionBudgetOutput>> {

    private final ImportBudgetAdapter adapter;

    @Override
    public PageRecord<VersionBudgetOutput> execute(ListerVersionsBudgetInput input) {
        return adapter.lister(input);
    }
}
