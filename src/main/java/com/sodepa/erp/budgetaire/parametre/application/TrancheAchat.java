package com.sodepa.erp.budgetaire.parametre.application;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;

/**
 * Les cinq tranches d'achat de la SODEPA ([PM], [PF], recoupées sur [PB]).
 *
 * <p>
 * Chaque tranche commence au seuil de son paramètre et finit juste avant le
 * seuil de la suivante ; la première commence à 0. Les montants ne sont pas
 * ici : ils se lisent dans la table datée, à la date de l'opération.
 * </p>
 */
public enum TrancheAchat {

    SANS_COMMANDE("Achat sans commande, caisse B", null),
    TROIS_PRO_FORMA("Trois pro forma, bon d'engagement seul", CodeParametre.ACHAT_TROIS_PRO_FORMA),
    BON_COMMANDE("Bon de commande, fournisseurs agréés", CodeParametre.ACHAT_BON_COMMANDE),
    LETTRE_COMMANDE("Lettre commande", CodeParametre.ACHAT_LETTRE_COMMANDE),
    MARCHE("Marché", CodeParametre.ACHAT_MARCHE);

    private final String libelle;
    private final CodeParametre seuil;

    TrancheAchat(String libelle, CodeParametre seuil) {
        this.libelle = libelle;
        this.seuil = seuil;
    }

    public String libelle() {
        return libelle;
    }

    /** Paramètre qui fixe le début de la tranche ; {@code null} pour la première, qui commence à 0. */
    public CodeParametre seuil() {
        return seuil;
    }
}
