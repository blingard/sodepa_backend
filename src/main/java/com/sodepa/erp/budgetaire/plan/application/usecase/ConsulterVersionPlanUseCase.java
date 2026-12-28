package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanDetailOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Une version du plan et l'arbre qu'elle a signé. */
@Service
@RequiredArgsConstructor
public class ConsulterVersionPlanUseCase implements UseCase<UUID, VersionPlanDetailOutput> {

    private final HistoriquePlansAdapter adapter;

    @Override
    public VersionPlanDetailOutput execute(UUID input) {
        return adapter.consulter(input);
    }
}
