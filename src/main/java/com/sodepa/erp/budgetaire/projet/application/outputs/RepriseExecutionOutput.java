package com.sodepa.erp.budgetaire.projet.application.outputs;

import java.util.List;

/** @param ignorees lignes de l'exercice en cours qu'on n'a pas pu reprendre, avec la raison */
public record RepriseExecutionOutput(int reprises, List<String> ignorees, PropositionBudgetOutput proposition) {
}
