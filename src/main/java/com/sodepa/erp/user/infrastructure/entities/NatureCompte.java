package com.sodepa.erp.user.infrastructure.entities;

/**
 * Nature d'un compte, fixée à sa création et jamais modifiée (US-HAB-001).
 * <p>
 * Elle dit d'où viennent les droits du compte. Celui d'un employé les reçoit de
 * son poste : quand l'employé change de poste, ses droits suivent, sans reliquat
 * attribué à la main. Un compte hors employé (consultant, auditeur, compte
 * racine) n'occupe aucun poste : il reçoit des profils, datés, et a une fin
 * d'accès. Une seule nature par compte, sans passage de l'une à l'autre : un
 * compte hors employé ne devient jamais celui d'un employé, ni l'inverse.
 * </p>
 */
public enum NatureCompte {

    /** Compte né de la création d'un employé ; droits venus de ses postes, d'une délégation, de dérogations. */
    EMPLOYE("Employé"),

    /** Compte créé depuis l'écran Utilisateurs ; droits venus de ses profils et de dérogations. */
    HORS_EMPLOYE("Hors employé");

    private final String libelle;

    NatureCompte(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
