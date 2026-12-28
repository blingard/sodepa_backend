package com.sodepa.erp.budgetaire.plan.application.controle;

/**
 * Erreur ou avertissement du rapport d'import, rattaché à sa place dans le fichier.
 *
 * @param onglet  onglet en cause ({@code Plan}, {@code Indicateurs}) ; absent
 *                pour une erreur qui vise le fichier entier
 * @param ligne   ligne du classeur, en-tête compris ; absente pour une erreur
 *                qui ne vise pas une ligne (élément absent du fichier, par exemple)
 * @param colonne colonne en cause, par son en-tête
 * @param code    code de l'erreur, pour le programme
 * @param message explication, pour l'utilisateur
 */
public record ErreurPlan(String onglet, Integer ligne, String colonne, String code, String message) {

    /** Erreur sur le fichier entier. */
    public static ErreurPlan fichier(String code, String message) {
        return new ErreurPlan(null, null, null, code, message);
    }
}
