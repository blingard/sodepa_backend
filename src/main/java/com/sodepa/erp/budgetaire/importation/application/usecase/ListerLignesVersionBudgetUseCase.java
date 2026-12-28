package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.importation.application.inputs.LignesVersionBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.outputs.LigneVersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Lignes d'une version importée (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class ListerLignesVersionBudgetUseCase implements UseCase<LignesVersionBudgetInput, PageRecord<LigneVersionBudgetOutput>> {

    private final ImportBudgetAdapter adapter;

    @Override
    public PageRecord<LigneVersionBudgetOutput> execute(LignesVersionBudgetInput input) {
        return adapter.lignesDeVersion(input);
    }
}
