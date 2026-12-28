package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.ImputerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Choisit ou change la ligne d'un encaissement (US-BUD-401). */
@Service
@RequiredArgsConstructor
public class ImputerEncaissementUseCase implements UseCase<ImputerEncaissementInput, EncaissementOutput> {

    private final EncaissementAdapter adapter;

    @Override
    public EncaissementOutput execute(ImputerEncaissementInput input) {
        return adapter.imputer(input);
    }
}
