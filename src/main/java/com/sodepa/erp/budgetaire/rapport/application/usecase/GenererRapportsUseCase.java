package com.sodepa.erp.budgetaire.rapport.application.usecase;

import com.sodepa.erp.budgetaire.rapport.application.inputs.GenererRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.GenerationRapportsOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Crée les rapports manquants d'une période terminée (US-BUD-405). */
@Service
@RequiredArgsConstructor
public class GenererRapportsUseCase implements UseCase<GenererRapportsInput, GenerationRapportsOutput> {

    private final RapportAdapter adapter;

    @Override
    public GenerationRapportsOutput execute(GenererRapportsInput input) {
        return adapter.genererRapports(input);
    }
}
