package com.sodepa.erp.budgetaire.parametre.application.usecase;

import com.sodepa.erp.budgetaire.parametre.application.inputs.ProcedureAchatInput;
import com.sodepa.erp.budgetaire.parametre.application.outputs.ProcedureAchatOutput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** La procédure d'achat d'un montant à une date. */
@Service
@RequiredArgsConstructor
public class DeterminerProcedureAchatUseCase implements UseCase<ProcedureAchatInput, ProcedureAchatOutput> {

    private final ParametreBudgetaireAdapter adapter;

    @Override
    public ProcedureAchatOutput execute(ProcedureAchatInput input) {
        return adapter.procedureAchat(input);
    }
}
