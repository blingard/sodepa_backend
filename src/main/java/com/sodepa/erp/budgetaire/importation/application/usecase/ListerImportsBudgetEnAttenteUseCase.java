package com.sodepa.erp.budgetaire.importation.application.usecase;

import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.importation.application.outputs.VersionBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Imports du budget en attente de décision (US-BUD-111). */
@Service
@RequiredArgsConstructor
public class ListerImportsBudgetEnAttenteUseCase implements UseCase<Pageable, PageRecord<DemandeBudgetaireOutput<VersionBudgetOutput>>> {

    private final ImportBudgetAdapter adapter;

    @Override
    public PageRecord<DemandeBudgetaireOutput<VersionBudgetOutput>> execute(Pageable input) {
        return adapter.demandesEnAttente(input);
    }
}
