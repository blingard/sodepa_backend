package com.sodepa.erp.budgetaire.paiement.application.usecase;

import com.sodepa.erp.budgetaire.paiement.application.ResultatPaiement;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Constate un paiement de la Trésorerie (US-BUD-216). */
@Service
@RequiredArgsConstructor
public class ConstaterPaiementUseCase implements UseCase<ConstaterPaiementInput, ResultatPaiement> {

    private final PaiementAdapter adapter;

    @Override
    public ResultatPaiement execute(ConstaterPaiementInput input) {
        return adapter.constater(input);
    }
}
