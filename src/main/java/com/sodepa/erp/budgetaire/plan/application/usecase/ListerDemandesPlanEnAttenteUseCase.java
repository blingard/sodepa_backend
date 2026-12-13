package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.utils.PageRecord;
import org.springframework.data.domain.Pageable;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Imports de plan en attente de décision, hors ceux de l'appelant. */
@Service
@RequiredArgsConstructor
public class ListerDemandesPlanEnAttenteUseCase implements UseCase<Pageable, PageRecord<DemandeBudgetaireOutput<VersionPlanOutput>>> {

    private final PlanCodificationAdapter adapter;

    @Override
    public PageRecord<DemandeBudgetaireOutput<VersionPlanOutput>> execute(Pageable input) {
        return adapter.demandesEnAttente(input);
    }
}
