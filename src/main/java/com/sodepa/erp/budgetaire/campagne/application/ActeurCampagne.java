package com.sodepa.erp.budgetaire.campagne.application;

/** Qui la procédure charge d'une étape ; sert à adresser les relances. */
public enum ActeurCampagne {
    DPD,
    DIRECTION_GENERALE,
    SECRETARIAT_DG,
    /** DCAI, CSPP, contrôle de gestion et Service du Budget. */
    EVALUATEURS,
    CHEFS_DE_PROGRAMME,
    UNITES,
    GROUPE_DE_TRAVAIL,
    SERVICE_DU_BUDGET
}
