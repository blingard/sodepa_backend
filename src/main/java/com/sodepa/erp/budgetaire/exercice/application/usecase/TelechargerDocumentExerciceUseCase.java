package com.sodepa.erp.budgetaire.exercice.application.usecase;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DocumentExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.utils.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Télécharge une pièce d'un exercice archivée dans la GED, comme la résolution du CA (US-BUD-102). */
@Service
@RequiredArgsConstructor
public class TelechargerDocumentExerciceUseCase implements UseCase<DocumentExerciceInput, FichierExport> {

    private final ExerciceBudgetaireAdapter adapter;

    @Override
    public FichierExport execute(DocumentExerciceInput input) {
        return adapter.document(input);
    }
}
