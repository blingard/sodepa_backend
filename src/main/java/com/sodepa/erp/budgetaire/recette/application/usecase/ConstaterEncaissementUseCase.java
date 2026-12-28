package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Enregistre un encaissement et l'impute (US-BUD-401). */
@Service
@RequiredArgsConstructor
public class ConstaterEncaissementUseCase implements UseCase<ConstaterEncaissementInput, EncaissementOutput> {

    private final EncaissementAdapter adapter;

    @Override
    public EncaissementOutput execute(ConstaterEncaissementInput input) {
        return adapter.constater(input);
    }
}
