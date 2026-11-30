package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet une nouvelle valeur datée d'un paramètre. */
@Service
@RequiredArgsConstructor
public class ProgrammerValeurUseCase implements UseCase<ProgrammerValeurInput, SubmissionOutput> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(ProgrammerValeurInput input) {
        return adapter.initProgrammer(input);
    }
}
