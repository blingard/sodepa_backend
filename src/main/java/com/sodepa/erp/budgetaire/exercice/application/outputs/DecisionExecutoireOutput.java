package com.sodepa.erp.budgetaire.exercice.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Décision du Directeur Général qui a rendu le budget d'un exercice
 * exécutoire (US-BUD-103) : sa date est celle de l'ouverture des crédits.
 *
 * @param reference      numéro de la décision, par exemple « DG-2026-087 »
 * @param date           date de la décision, qui ouvre les crédits (RG-BUD-038)
 * @param documentId     document signé, archivé dans la GED ; se télécharge par
 *                       {@code GET /api/budget/exercices/{annee}/documents/{documentId}}
 * @param fichier        nom du fichier archivé
 * @param enregistreePar auteur de l'enregistrement
 * @param enregistreeLe  instant de l'enregistrement
 */
public record DecisionExecutoireOutput(
        String reference,
        LocalDate date,
        UUID documentId,
        String fichier,
        String enregistreePar,
        Instant enregistreeLe
) {

    /** La décision de l'exercice, ou {@code null} tant qu'il n'est pas exécutoire. */
    public static DecisionExecutoireOutput depuis(ExerciceBudgetaireEntity e) {
        if (e.getDecisionExecutoireReference() == null) {
            return null;
        }
        return new DecisionExecutoireOutput(e.getDecisionExecutoireReference(), e.getDecisionExecutoireDate(),
                e.getDecisionExecutoireDocumentId(), e.getDecisionExecutoireFichier(), e.getRenduExecutoirePar(),
                e.getRenduExecutoireLe());
    }
}
