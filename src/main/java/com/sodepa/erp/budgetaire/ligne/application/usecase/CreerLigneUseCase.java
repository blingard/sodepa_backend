package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet la création d'une ligne budgétaire. */
@Service
@RequiredArgsConstructor
public class CreerLigneUseCase implements UseCase<CreerLigneInput, SubmissionOutput> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(CreerLigneInput input) {
        return adapter.initCreer(input);
    }
}
