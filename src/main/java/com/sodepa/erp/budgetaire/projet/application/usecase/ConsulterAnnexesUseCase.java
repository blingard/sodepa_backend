package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte les annexes du projet de budget (US-BUD-514). */
@Service
@RequiredArgsConstructor
public class ConsulterAnnexesUseCase implements UseCase<ProjetInput, AnnexesOutput> {

    private final AnnexeAdapter adapter;

    @Override
    public AnnexesOutput execute(ProjetInput input) {
        return adapter.consulterAnnexes(input);
    }
}
