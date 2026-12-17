package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles.RegleCreationExercice;
import com.sodepa.erp.share.doublons.RegleDeCreation;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Ouverture d'un exercice budgétaire, en préparation, par une étape de circuit. */
@Component
@RequiredArgsConstructor
public class ExerciceBudgetaireCreateurCircuit
        implements CreateurEntite<ExerciceBudgetaireCreateurCircuit.CreationExerciceBudgetaireCircuit> {

    public record CreationExerciceBudgetaireCircuit(
            @NotNull Integer annee
    ) {
    }

    private final ExerciceBudgetaireAdapter exerciceBudgetaireAdapter;
    private final RegleCreationExercice regleExercice;

    @Override
    public String type() {
        return "BUDGET_EXERCICE";
    }

    @Override
    public Class<CreationExerciceBudgetaireCircuit> formulaire() {
        return CreationExerciceBudgetaireCircuit.class;
    }

    /** Même contrôle que l'API : année dans les bornes, et pas encore prise. */
    @Override
    public RegleDeCreation<CreationExerciceBudgetaireCircuit> regle() {
        return regleExercice.pour(ExerciceBudgetaireCreateurCircuit::entree);
    }

    @Override
    public String creer(CreationExerciceBudgetaireCircuit f, ContexteCreation contexte) {
        return exerciceBudgetaireAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerExerciceInput entree(CreationExerciceBudgetaireCircuit f) {
        return new CreerExerciceInput(f.annee());
    }
}
