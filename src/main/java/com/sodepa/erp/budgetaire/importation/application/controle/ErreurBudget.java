package com.sodepa.erp.budgetaire.importation.application.controle;

/**
 * Erreur bloquante d'un fichier de budget.
 *
 * @param ligne   ligne de l'onglet Budget ; {@code null} pour une erreur du fichier entier
 * @param colonne colonne en cause, ou {@code null}
 * @param code    code stable, pour le programme
 * @param message phrase complète pour l'utilisateur, numéro de ligne compris
 */
public record ErreurBudget(Integer ligne, String colonne, String code, String message) {

    public static ErreurBudget fichier(String code, String message) {
        return new ErreurBudget(null, null, code, message);
    }

    public static ErreurBudget ligne(int ligne, String colonne, String code, String constat) {
        return new ErreurBudget(ligne, colonne, code, "Ligne " + ligne + " : " + constat);
    }
}
