package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.CompleterAnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Complète un plan annexé (US-BUD-514). */
@Service
@RequiredArgsConstructor
public class CompleterAnnexeUseCase implements UseCase<CompleterAnnexeInput, AnnexesOutput> {

    private final AnnexeAdapter adapter;

    @Override
    public AnnexesOutput execute(CompleterAnnexeInput input) {
        return adapter.completerAnnexe(input);
    }
}
