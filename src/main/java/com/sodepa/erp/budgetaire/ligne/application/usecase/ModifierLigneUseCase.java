package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet la modification du crédit ou de la source d'une ligne. */
@Service
@RequiredArgsConstructor
public class ModifierLigneUseCase implements UseCase<ModifierLigneInput, SubmissionOutput> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(ModifierLigneInput input) {
        return adapter.initModifier(input);
    }
}
