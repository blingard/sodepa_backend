package com.sodepa.erp.budgetaire.campagne.application.usecase;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.GroupeTravailAdapter;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Édite la décision du groupe de travail (US-BUD-503). */
@Service
@RequiredArgsConstructor
public class EditerDecisionGroupeUseCase implements UseCase<Integer, FichierExport> {

    private final GroupeTravailAdapter adapter;

    @Override
    public FichierExport execute(Integer input) {
        return adapter.editerDecision(input);
    }
}
