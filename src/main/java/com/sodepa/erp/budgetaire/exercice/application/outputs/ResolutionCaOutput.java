package com.sodepa.erp.budgetaire.exercice.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Résolution du Conseil d'Administration qui a approuvé le budget d'un
 * exercice (US-BUD-102).
 *
 * <p>
 * Dans l'aperçu d'une demande en attente, elle porte la résolution proposée :
 * le validateur la consulte avant de trancher, et {@code valideePar} reste vide.
 * </p>
 *
 * @param reference  numéro de la résolution, par exemple « RES-CA-2026-12 »
 * @param date       date de la résolution
 * @param documentId document signé, archivé dans la GED ; se télécharge par
 *                   {@code GET /api/budget/exercices/{annee}/documents/{documentId}}
 * @param fichier    nom du fichier archivé
 * @param soumisePar auteur de l'enregistrement
 * @param soumiseLe  date de l'enregistrement
 * @param valideePar validateur, différent de l'auteur
 * @param valideeLe  date de la validation
 */
public record ResolutionCaOutput(
        String reference,
        LocalDate date,
        UUID documentId,
        String fichier,
        String soumisePar,
        Instant soumiseLe,
        String valideePar,
        Instant valideeLe
) {

    /** La résolution de l'exercice, ou {@code null} tant qu'aucune n'est enregistrée. */
    public static ResolutionCaOutput depuis(ExerciceBudgetaireEntity e) {
        if (e.getResolutionCaReference() == null) {
            return null;
        }
        return new ResolutionCaOutput(e.getResolutionCaReference(), e.getResolutionCaDate(),
                e.getResolutionCaDocumentId(), e.getResolutionCaFichier(), e.getApprobationSoumisePar(),
                e.getApprobationSoumiseLe(), e.getApprobationValideePar(), e.getApprobationValideeLe());
    }
}
