package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.FicheRecettesInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.FicheRecettesAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Fiche mensuelle des recettes (US-BUD-402). */
@Service
@RequiredArgsConstructor
public class ConsulterFicheRecettesUseCase implements UseCase<FicheRecettesInput, FicheRecettesOutput> {

    private final FicheRecettesAdapter adapter;

    @Override
    public FicheRecettesOutput execute(FicheRecettesInput input) {
        return adapter.consulterFiche(input);
    }
}
