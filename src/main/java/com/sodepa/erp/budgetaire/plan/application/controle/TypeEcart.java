package com.sodepa.erp.budgetaire.plan.application.controle;

/**
 * Nature d'un écart entre un plan et le plan qu'il remplace, dans l'ordre où le
 * rapport les présente.
 */
public enum TypeEcart {

    /** Code absent du plan de départ. */
    CREATION,
    /** Code présent mais désactivé dans le plan de départ, de nouveau dans le plan. */
    REACTIVATION,
    /** Libellé, description, responsable ou indicateurs changés. */
    MODIFICATION,
    /** Code actif dans le plan de départ, absent du nouveau : il sera désactivé, jamais supprimé. */
    RETRAIT
}
