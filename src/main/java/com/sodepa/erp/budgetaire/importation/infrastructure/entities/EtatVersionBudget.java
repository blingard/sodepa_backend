package com.sodepa.erp.budgetaire.importation.infrastructure.entities;

/** État d'une version importée du budget. */
public enum EtatVersionBudget {
    /** En attente d'un second utilisateur : aucune ligne n'existe encore. */
    SOUMISE,
    /** Validée : ses lignes sont celles de l'exercice. */
    VALIDEE,
    REJETEE
}
