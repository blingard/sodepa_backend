package com.sodepa.erp.utils;

/**
 * Domaines fonctionnels des habilitations, dans l'ordre où l'écran
 * d'attribution les présente. Chaque valeur de {@link Permissions} en déclare
 * un. Le front traduit le libellé d'après le code ({@code permissions.domaines.<CODE>}) ;
 * le libellé français sert aux autres lecteurs du contrat.
 */
public enum DomainePermission {
    UTILISATEURS("Utilisateurs"),
    BANQUES("Banques"),
    TIERS("Tiers"),
    COMPTES("Comptes"),
    JOURNAUX("Journaux"),
    IMMOBILISATIONS("Immobilisations"),
    ECRITURES("Écritures"),
    ETATS_FINANCIERS("États financiers"),
    FISCALITE("Fiscalité et seuils de gestion"),
    MDM("Gouvernance des référentiels (MDM)"),
    NOTIFICATIONS("Notifications"),
    SYSTEME("Administration système"),
    EXERCICE("Exercices comptables et clôture"),
    BUDGET("Budget"),
    REGIES("Régies d'avances"),
    ORGANIGRAMME("Organigramme"),
    REFERENTIELS("Référentiel technique"),
    GED("Gestion électronique des documents"),
    CIRCUITS("Circuits de validation"),
    ANALYTIQUE("Comptabilité analytique"),
    FORMATION("Plan de formation"),
    PAIE("Paie"),
    CHEPTEL("Cheptel"),
    PERSONNEL("Personnel"),
    ACHATS("Achats & marchés"),
    MESSAGERIE("Messagerie professionnelle");

    private final String libelle;

    DomainePermission(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
