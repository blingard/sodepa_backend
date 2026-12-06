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
    OUVERTURE(Compteur.CREDIT_OUVERT),
    REALLOCATION(Compteur.CREDIT_OUVERT),
    MISE_DE_COTE(Compteur.MIS_DE_COTE),
    LIBERATION(Compteur.MIS_DE_COTE),
    ENGAGEMENT(Compteur.ENGAGE),
    DESENGAGEMENT(Compteur.ENGAGE),
    LIQUIDATION(Compteur.LIQUIDE),
    PAIEMENT(Compteur.PAYE),
    RECETTE(Compteur.REALISE);

    private final Compteur compteur;

    TypeMouvement(Compteur compteur) {
        this.compteur = compteur;
    }

    public Compteur compteur() {
        return compteur;
    }
}
