package com.sodepa.erp.utils;

/**
 * Composant applicatif `MakerCheckerEntityName` du système ERP SODEPA.
 */
public enum MakerCheckerEntityName {
    // Opération d'un module exécutée au terme de son circuit (voir SousCircuit).
    OPERATION,
    BANQUE, FISCALYEARCLOSING, TIERS, COMPTE, ECRITURE, IMMOBILISATION, JOURNAL, LIGNEECRITURE, LIGNERELEVEBANCAIRE, RELEVEBANCAIRE, USER,
    MARCHE_RECEPTION_PV, LIQUIDATION_FACTURE, MARCHE_DOSSIER, FOURNISSEUR, EXPRESSION_BESOIN,
    EMPLOYE, DEROGATION_PERMISSION,
    UNITE_ORGANISATIONNELLE, POSTE, AFFECTATION_POSTE, DELEGATION_SIGNATURE,
    REGIE_APPROVISIONNEMENT, REGIE_DEPENSE,
    BOVIN_NAISSANCE, BOVIN_MOUVEMENT, BOVIN_SORTIE, HERD_COMPOSITION,
    PAIE_PERIODE, PAIE_VARIABLE,
    // Profils d'un compte (attribution, retrait), d'un poste (rattachement, détachement),
    // création/modification d'un profil fonctionnel et matrice SoD (#208, #217).
    PROFIL_COMPTE, PROFIL_POSTE, PROFIL_FONCTIONNEL, REGLE_SOD,
    // Remise d'un mot de passe provisoire à un compte sensible, sous quatre yeux (#224).
    MOT_DE_PASSE_PROVISOIRE,
    /*
     * Types de l'ancien paquet budget/, supprimé. Plus aucun code ne les soumet ni ne les
     * valide ; ils restent déclarés parce que maker_checker_requests.entity_name est lu en
     * @Enumerated(STRING) : une demande déjà enregistrée avec ces valeurs ne se chargerait plus.
     * À retirer une fois ces lignes purgées.
     */
    BUDGET_PLAN, BUDGET_ENGAGEMENT, BUDGET_REALLOCATION,
    BUDGET_EXERCICE, BUDGET_NOMENCLATURE, BUDGET_STRUCTURE, BUDGET_NATURE, BUDGET_SOURCE_FINANCEMENT,
    BUDGET_PARAMETRE, BUDGET_LIGNE, BUDGET_PLAN_CODIFICATION, BUDGET_IMPORT, BUDGET_POINT_CONTROLE
}
