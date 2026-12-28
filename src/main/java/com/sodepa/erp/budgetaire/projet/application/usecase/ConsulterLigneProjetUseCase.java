package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Consulte l'origine et les arbitrages d'une ligne (US-BUD-510, US-BUD-511). */
@Service
@RequiredArgsConstructor
public class ConsulterLigneProjetUseCase implements UseCase<LigneProjetInput, LigneProjetDetailOutput> {

    private final LectureProjet adapter;

    @Override
    public LigneProjetDetailOutput execute(LigneProjetInput input) {
        return adapter.consulterLigneProjet(input);
    }
}
