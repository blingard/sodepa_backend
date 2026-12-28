package com.sodepa.erp.budgetaire.situation.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.situation.application.AxeSituation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Situation d'un exercice à l'instant de la lecture : totaux et regroupements.
 *
 * @param perimetreGlobal faux quand les montants se limitent aux structures de l'utilisateur
 */
public record SituationOutput(UUID exerciceId, int annee, EtatExercice etat, AxeSituation axe, Instant lueLe,
                              boolean perimetreGlobal, MontantsSituation depenses, MontantsSituation recettes,
                              List<GroupeSituationOutput> groupes) {
}
