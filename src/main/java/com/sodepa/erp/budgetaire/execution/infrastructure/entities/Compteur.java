package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

/**
 * Compteur d'une ligne que fait varier un mouvement (RG-BUD-024).
 *
 * <p>
 * Chaque type de mouvement touche un seul compteur : la somme des mouvements
 * d'un compteur redonne sa valeur, ce qui rend tout montant explicable.
 * </p>
 */
public enum Compteur {
    CREDIT_OUVERT,
    MIS_DE_COTE,
    ENGAGE,
    LIQUIDE,
    PAYE,
    REALISE
}
