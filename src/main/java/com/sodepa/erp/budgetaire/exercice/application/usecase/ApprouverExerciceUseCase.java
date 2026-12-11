package com.sodepa.erp.budgetaire.exercice.application.usecase;

import com.sodepa.erp.budgetaire.exercice.application.inputs.ApprouverExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet l'approbation du budget par le Conseil d'Administration au maker-checker (US-BUD-102). */
@Service
@RequiredArgsConstructor
public class ApprouverExerciceUseCase implements UseCase<ApprouverExerciceInput, SubmissionOutput> {

    private final ExerciceBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(ApprouverExerciceInput input) {
        return adapter.initApprouver(input);
    }
}
