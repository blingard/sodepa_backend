package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.inputs.ListerLignesProjetInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Liste les lignes d'un projet de budget (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ListerLignesProjetUseCase implements UseCase<ListerLignesProjetInput, PageRecord<LigneProjetOutput>> {

    private final LectureProjet adapter;

    @Override
    public PageRecord<LigneProjetOutput> execute(ListerLignesProjetInput input) {
        return adapter.listerLignesProjet(input);
    }
}
