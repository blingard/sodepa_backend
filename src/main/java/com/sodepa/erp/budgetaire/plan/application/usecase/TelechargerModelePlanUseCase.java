package com.sodepa.erp.budgetaire.plan.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Modèle d'import du plan de codification, prérempli avec le plan en vigueur (US-BUD-106). */
@Service
@RequiredArgsConstructor
public class TelechargerModelePlanUseCase implements UseCase<Void, FichierExport> {

    private final PlanCodificationAdapter adapter;

    @Override
    public FichierExport execute(Void input) {
        return adapter.modele();
    }
}
