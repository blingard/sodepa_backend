package com.sodepa.erp.budgetaire.projet.application.usecase;

import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetResumeOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/** Liste les projets de budget d'un exercice (US-BUD-510). */
@Service
@RequiredArgsConstructor
public class ListerProjetsUseCase implements UseCase<Integer, List<ProjetResumeOutput>> {

    private final LectureProjet adapter;

    @Override
    public List<ProjetResumeOutput> execute(Integer input) {
        return adapter.listerProjets(input);
    }
}
