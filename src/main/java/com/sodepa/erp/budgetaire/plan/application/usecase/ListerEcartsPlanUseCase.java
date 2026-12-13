package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.inputs.EcartsPlanInput;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Écarts conservés d'une version du plan, par type puis par code. */
@Service
@RequiredArgsConstructor
public class ListerEcartsPlanUseCase implements UseCase<EcartsPlanInput, PageRecord<EcartPlan>> {

    private final PlanCodificationAdapter adapter;

    @Override
    public PageRecord<EcartPlan> execute(EcartsPlanInput input) {
        return adapter.ecarts(input);
    }
}
