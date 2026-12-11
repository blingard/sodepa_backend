package com.sodepa.erp.authorisation.application;

/**
 * Opération demandée sur les profils (#208), portée par la charge de la
 * demande maker-checker : le type maker-checker seul (CREATE, DELETE) ne dit
 * pas au valideur ce qu'il approuve.
 */
public enum OperationProfil {
    /** Attribuer un profil à un compte hors employé. */
    ATTRIBUER,
    /** Retirer un profil attribué à un compte. */
    RETIRER,
    /** Rattacher un profil à un poste : ses titulaires en reçoivent les permissions. */
    RATTACHER,
    /** Détacher un profil d'un poste. */
    DETACHER,
    /** Créer ou modifier un profil fonctionnel et ses permissions (#217, CRIT-01). */
    CREER_OU_MODIFIER_PROFIL,
    /** Créer ou modifier une règle de séparation des tâches SoD (#217, HIGH-01). */
    CREER_OU_MODIFIER_REGLE_SOD
}
