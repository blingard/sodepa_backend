package com.sodepa.erp.budgetaire.execution.infrastructure.entities;

/**
 * Les neuf types de mouvement du journal (modèle de données, § 4 de la
 * spécification), chacun rattaché au compteur qu'il fait varier.
 *
 * <p>
 * US-BUD-113 écrit l'ouverture, la mise de côté, la libération, l'engagement
 * et le désengagement. Les autres arrivent avec leurs stories : réallocation
 * (307), liquidation (214), paiement (216), recette (401). Le montant d'un
 * mouvement est signé : une libération ou un désengagement est négatif, et un
 * mouvement inverse a le signe opposé de celui qu'il corrige.
 * </p>
 */
public enum TypeMouvement {
    OUVERTURE(Compteur.CREDIT_OUVERT, "Ouverture"),
    REALLOCATION(Compteur.CREDIT_OUVERT, "Réallocation"),
    MISE_DE_COTE(Compteur.MIS_DE_COTE, "Mise de côté"),
    LIBERATION(Compteur.MIS_DE_COTE, "Libération"),
    ENGAGEMENT(Compteur.ENGAGE, "Engagement"),
    DESENGAGEMENT(Compteur.ENGAGE, "Désengagement"),
    LIQUIDATION(Compteur.LIQUIDE, "Liquidation"),
    PAIEMENT(Compteur.PAYE, "Paiement"),
    RECETTE(Compteur.REALISE, "Recette");

    private final Compteur compteur;
    private final String libelle;

    TypeMouvement(Compteur compteur, String libelle) {
        this.compteur = compteur;
        this.libelle = libelle;
    }

    /** Libellé français, celui des exports (US-BUD-114). */
    public String libelle() {
        return libelle;
    }

    public Compteur compteur() {
        return compteur;
    }
}
