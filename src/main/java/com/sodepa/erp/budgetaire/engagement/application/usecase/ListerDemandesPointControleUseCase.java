package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PointControleOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Demandes en attente sur la liste de contrôle. */
@Service
@RequiredArgsConstructor
public class ListerDemandesPointControleUseCase implements UseCase<Pageable, PageRecord<DemandeBudgetaireOutput<PointControleOutput>>> {

    private final PointControleAdapter adapter;

    @Override
    public PageRecord<DemandeBudgetaireOutput<PointControleOutput>> execute(Pageable input) {
        return adapter.demandesEnAttente(input);
    }
}
