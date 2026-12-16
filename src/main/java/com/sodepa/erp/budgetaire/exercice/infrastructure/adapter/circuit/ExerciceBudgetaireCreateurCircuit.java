package com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.circuit;

import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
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

    @Override
    public String type() {
        return "BUDGET_EXERCICE";
    }

    @Override
    public Class<CreationExerciceBudgetaireCircuit> formulaire() {
        return CreationExerciceBudgetaireCircuit.class;
    }

    @Override
    public void verifier(CreationExerciceBudgetaireCircuit f) {
        exerciceBudgetaireAdapter.controlerCreation(entree(f));
    }

    @Override
    public String creer(CreationExerciceBudgetaireCircuit f, ContexteCreation contexte) {
        return exerciceBudgetaireAdapter.creerDepuisCircuit(entree(f), contexte.makerId(), contexte.checkerId()).toString();
    }

    private static CreerExerciceInput entree(CreationExerciceBudgetaireCircuit f) {
        return new CreerExerciceInput(f.annee());
    }
}
