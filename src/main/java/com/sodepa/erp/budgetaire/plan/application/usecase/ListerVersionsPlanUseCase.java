package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

/** Versions du plan de codification, par date d'effet décroissante. */
@Service
@RequiredArgsConstructor
public class ListerVersionsPlanUseCase implements UseCase<Pageable, PageRecord<VersionPlanOutput>> {

    private final HistoriquePlansAdapter adapter;

    @Override
    public PageRecord<VersionPlanOutput> execute(Pageable input) {
        return adapter.lister(input);
    }
}
