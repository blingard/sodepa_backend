package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.importation.application.inputs.ImporterBudgetInput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet l'import d'un budget (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class ImporterBudgetUseCase implements UseCase<ImporterBudgetInput, SubmissionOutput> {

    private final ImportBudgetAdapter adapter;

    @Override
    public SubmissionOutput execute(ImporterBudgetInput input) {
        return adapter.initImporter(input);
    }
}
