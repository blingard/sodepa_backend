package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.plan.application.inputs.DocumentPlanInput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Pièce d'une version du plan : plan signé ou classeur importé. */
@Service
@RequiredArgsConstructor
public class TelechargerDocumentPlanUseCase implements UseCase<DocumentPlanInput, FichierExport> {

    private final PlanCodificationAdapter adapter;

    @Override
    public FichierExport execute(DocumentPlanInput input) {
        return adapter.document(input);
    }
}
