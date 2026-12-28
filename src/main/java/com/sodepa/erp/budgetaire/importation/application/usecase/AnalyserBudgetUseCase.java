package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.importation.application.inputs.ImporterBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.outputs.RapportBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Analyse un fichier de budget sans rien écrire (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class AnalyserBudgetUseCase implements UseCase<ImporterBudgetInput, RapportBudgetOutput> {

    private final ImportBudgetAdapter adapter;

    @Override
    public RapportBudgetOutput execute(ImporterBudgetInput input) {
        return adapter.analyser(input);
    }
}
