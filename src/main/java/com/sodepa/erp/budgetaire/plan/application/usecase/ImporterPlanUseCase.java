package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.plan.application.inputs.ImporterPlanInput;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumission d'une version signée du plan de codification. */
@Service
@RequiredArgsConstructor
public class ImporterPlanUseCase implements UseCase<ImporterPlanInput, SubmissionOutput> {

    private final PlanCodificationAdapter adapter;

    @Override
    public SubmissionOutput execute(ImporterPlanInput input) {
        return adapter.initImporter(input);
    }
}
