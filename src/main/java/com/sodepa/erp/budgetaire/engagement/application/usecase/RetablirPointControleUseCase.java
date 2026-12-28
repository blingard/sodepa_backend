package com.sodepa.erp.budgetaire.engagement.application.usecase;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Demande le rétablissement d'un point de contrôle. */
@Service
@RequiredArgsConstructor
public class RetablirPointControleUseCase implements UseCase<ChangerEtatInput, SubmissionOutput> {

    private final PointControleAdapter adapter;

    @Override
    public SubmissionOutput execute(ChangerEtatInput input) {
        return adapter.initRetablir(input);
    }
}
