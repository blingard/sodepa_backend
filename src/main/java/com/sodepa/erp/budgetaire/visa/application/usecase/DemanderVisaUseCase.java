package com.sodepa.erp.budgetaire.visa.application.usecase;

import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Demande le visa de TDR ou d'une fiche d'entretien (US-BUD-201). */
@Service
@RequiredArgsConstructor
public class DemanderVisaUseCase implements UseCase<DemanderVisaInput, VisaOutput> {

    private final VisaBudgetaireAdapter adapter;

    @Override
    public VisaOutput execute(DemanderVisaInput input) {
        return adapter.demander(input);
    }
}
