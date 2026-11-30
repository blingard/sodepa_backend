package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.inputs.AnnulerValeurInput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet l'annulation d'une valeur programmée. */
@Service
@RequiredArgsConstructor
public class AnnulerValeurUseCase implements UseCase<AnnulerValeurInput, SubmissionOutput> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(AnnulerValeurInput input) {
        return adapter.initAnnuler(input);
    }
}
