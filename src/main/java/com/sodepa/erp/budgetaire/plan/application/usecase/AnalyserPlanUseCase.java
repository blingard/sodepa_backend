package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.inputs.AnalyserPlanInput;
import com.sodepa.erp.budgetaire.plan.application.outputs.RapportPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Analyse à blanc d'un fichier de plan de codification : le rapport, sans rien écrire. */
@Service
@RequiredArgsConstructor
public class AnalyserPlanUseCase implements UseCase<AnalyserPlanInput, RapportPlanOutput> {

    private final PlanCodificationAdapter adapter;

    @Override
    public RapportPlanOutput execute(AnalyserPlanInput input) {
        return adapter.analyser(input);
    }
}
