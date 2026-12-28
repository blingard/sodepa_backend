package com.sodepa.erp.budgetaire.importation.application.controle;

/**
 * Ligne de l'onglet Budget telle que lue, en texte, avant tout contrôle.
 *
 * @param ligne numéro de la ligne dans la feuille, celui que voit l'utilisateur dans Excel
 */
public record LigneBudgetBrute(int ligne, String structure, String element, String nature, String source,
                               String credit, String commentaire) {
}
