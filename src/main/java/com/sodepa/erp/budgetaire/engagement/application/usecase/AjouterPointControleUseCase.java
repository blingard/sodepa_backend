package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.engagement.application.inputs.AjouterPointControleInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Demande l'ajout d'un point de contrôle (US-BUD-206). */
@Service
@RequiredArgsConstructor
public class AjouterPointControleUseCase implements UseCase<AjouterPointControleInput, SubmissionOutput> {

    private final PointControleAdapter adapter;

    @Override
    public SubmissionOutput execute(AjouterPointControleInput input) {
        return adapter.initAjouter(input);
    }
}
