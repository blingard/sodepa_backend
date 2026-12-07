package com.sodepa.erp.budgetaire.exercice.application.inputs;

import java.util.UUID;

/**
 * Pièce d'un exercice à télécharger : la résolution du CA, approuvée ou
 * proposée dans une demande en attente.
 *
 * @param annee      exercice auquel la pièce doit être liée
 * @param documentId document de la GED
 */
public record DocumentExerciceInput(int annee, UUID documentId) {
}
