package com.sodepa.erp.budgetaire.recette.application.usecase;

import com.sodepa.erp.budgetaire.recette.application.inputs.AnnulerEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.EncaissementAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Annule un encaissement enregistré par erreur (US-BUD-401). */
@Service
@RequiredArgsConstructor
public class AnnulerEncaissementUseCase implements UseCase<AnnulerEncaissementInput, EncaissementOutput> {

    private final EncaissementAdapter adapter;

    @Override
    public EncaissementOutput execute(AnnulerEncaissementInput input) {
        return adapter.annuler(input);
    }
}
