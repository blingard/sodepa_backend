package com.sodepa.erp.budgetaire.paie.application.usecase;

import com.sodepa.erp.budgetaire.paie.application.inputs.MoisPaieInput;
import com.sodepa.erp.budgetaire.paie.application.outputs.PaieMoisOutput;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Signe tous les bons de la paie du mois (US-BUD-221). */
@Service
@RequiredArgsConstructor
public class SignerPaieUseCase implements UseCase<MoisPaieInput, PaieMoisOutput> {

    private final PaieBudgetaireAdapter adapter;

    @Override
    public PaieMoisOutput execute(MoisPaieInput input) {
        return adapter.signer(input);
    }
}
