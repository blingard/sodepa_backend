package com.sodepa.erp.budgetaire.exercice.application.outputs;

/**
 * Résultat de la décision exécutoire (US-BUD-103) : l'exercice, désormais
 * exécutoire, et ce que l'ouverture des crédits a porté au journal.
 *
 * @param exercice       l'exercice, avec sa décision
 * @param lignesOuvertes nombre de lignes dont le crédit s'est ouvert ; une ligne
 *                       à crédit nul ne reçoit pas de mouvement
 * @param creditOuvert   total des crédits ouverts, en FCFA
 */
public record BudgetExecutoireOutput(ExerciceBudgetaireOutput exercice, int lignesOuvertes, long creditOuvert) {
}
