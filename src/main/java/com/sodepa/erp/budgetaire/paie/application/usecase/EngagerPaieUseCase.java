package com.sodepa.erp.budgetaire.paie.application.usecase;

import com.sodepa.erp.budgetaire.paie.application.inputs.EngagerPaieInput;
import com.sodepa.erp.budgetaire.paie.application.outputs.ResultatPaieOutput;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Engage la paie du mois (US-BUD-221). */
@Service
@RequiredArgsConstructor
public class EngagerPaieUseCase implements UseCase<EngagerPaieInput, ResultatPaieOutput> {

    private final PaieBudgetaireAdapter adapter;

    @Override
    public ResultatPaieOutput execute(EngagerPaieInput input) {
        return adapter.engager(input);
    }
}
