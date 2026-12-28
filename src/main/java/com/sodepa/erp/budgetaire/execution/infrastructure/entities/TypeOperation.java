package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

/**
 * Nature d'une opération budgétaire : ce que l'appelant demande au budget
 * (F-BUD-035). Une opération écrit un ou plusieurs mouvements ; un engagement,
 * par exemple, libère le reliquat de son visa puis engage.
 */
public enum TypeOperation {
    /** Ouverture des crédits par la décision exécutoire (US-BUD-103). */
    OUVERTURE("Ouverture"),
    /** Visa budgétaire : met de côté (RG-BUD-023). */
    MISE_DE_COTE("Mise de côté"),
    /** Visa abandonné : son reliquat revient au disponible. */
    LIBERATION("Libération"),
    /** Bon d'engagement signé : consomme son visa et engage. */
    ENGAGEMENT("Engagement"),
    /** Annulation de tout ou partie d'un engagement (RG-BUD-036). */
    DESENGAGEMENT("Désengagement"),
    /** Service fait : ce que la SODEPA doit sur un engagement (US-BUD-214). */
    LIQUIDATION("Liquidation"),
    /** Paiement constaté par la Trésorerie (US-BUD-216). */
    PAIEMENT("Paiement"),
    /** Dépenses réelles d'une caisse, imputées sur leurs lignes (US-BUD-222). */
    JUSTIFICATION("Justification de caisse"),
    /** Encaissement imputé sur une ligne de produits (RG-BUD-026). */
    RECETTE("Recette"),
    /** Crédit déplacé d'une ligne à une autre par une réallocation décidée (US-BUD-307). */
    REALLOCATION("Réallocation"),
    /** Mouvements inverses d'une opération erronée (RG-BUD-032). */
    CORRECTION("Correction");

    private final String libelle;

    TypeOperation(String libelle) {
        this.libelle = libelle;
    }

    /** Libellé français, celui des exports (US-BUD-114). */
    public String libelle() {
        return libelle;
    }

    /** Sens que doivent avoir les lignes imputées ; nul si l'opération accepte les deux. */
    public SensBudgetaire sensAttendu() {
        return switch (this) {
            case MISE_DE_COTE, ENGAGEMENT, JUSTIFICATION, REALLOCATION -> SensBudgetaire.DEPENSE;
            case RECETTE -> SensBudgetaire.RECETTE;
            default -> null;
        };
    }

    /** L'opération solde ou inverse son origine : elle en touche toutes les lignes, sans les citer. */
    public boolean portantSurToutesLesLignesDeSonOrigine() {
        return this == LIBERATION || this == ENGAGEMENT || this == CORRECTION;
    }

    /** L'opération poursuit un engagement, dont les lignes ont pu changer depuis sa création. */
    public boolean portantSurUnEngagement() {
        return this == LIQUIDATION || this == JUSTIFICATION;
    }
}
