package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.AnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Joint un plan au budget (US-BUD-514). */
@Service
@RequiredArgsConstructor
public class JoindreAnnexeUseCase implements UseCase<AnnexeInput, AnnexesOutput> {

    private final AnnexeAdapter adapter;

    @Override
    public AnnexesOutput execute(AnnexeInput input) {
        return adapter.joindreAnnexe(input);
    }
}
