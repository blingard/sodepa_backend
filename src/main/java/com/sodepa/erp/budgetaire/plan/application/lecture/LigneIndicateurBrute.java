package com.sodepa.erp.budgetaire.plan.application.lecture;

/**
 * Ligne de l'onglet « Indicateurs », cellules en texte ; une cellule vide vaut {@code null}.
 *
 * @param ligne       numéro de la ligne dans le classeur, à partir de 1 (en-tête compris)
 * @param codeElement code de l'élément suivi
 * @param libelle     ce que l'on mesure
 * @param unite       unité de la cible
 * @param cible       cible, en nombre écrit sans séparateur de milliers ({@code 95}, {@code 0.5})
 */
public record LigneIndicateurBrute(
        int ligne,
        String codeElement,
        String libelle,
        String unite,
        String cible
) {
}
