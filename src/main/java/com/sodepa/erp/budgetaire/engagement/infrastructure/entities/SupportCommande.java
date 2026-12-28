package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

/** Support de la commande, selon la tranche du montant (RG-BUD-006, 007). */
public enum SupportCommande {
    /** Moins de 100 000 FCFA : l'achat passe par la caisse B. */
    AUCUN("Aucune commande, caisse B"),
    BON_ENGAGEMENT("Bon d'engagement seul"),
    BON_COMMANDE("Bon de commande"),
    LETTRE_COMMANDE("Lettre commande"),
    MARCHE("Marché");

    private final String libelle;

    SupportCommande(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
