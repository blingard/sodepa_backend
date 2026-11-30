package com.sodepa.erp.budgetaire.ligne.application.usecase;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Soumet la suppression d'une ligne d'un exercice en préparation. */
@Service
@RequiredArgsConstructor
public class SupprimerLigneUseCase implements UseCase<ChangerEtatInput, SubmissionOutput> {

    private final LigneBudgetaireAdapter adapter;

    @Override
    public SubmissionOutput execute(ChangerEtatInput input) {
        return adapter.initSupprimer(input);
    }
}
