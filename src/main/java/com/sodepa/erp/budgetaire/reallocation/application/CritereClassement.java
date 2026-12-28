package com.sodepa.erp.budgetaire.reallocation.application;

import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;

/**
 * Critère de la table de décision (RG-BUD-018). Le niveau que donne chacun est
 * un paramètre daté : la Direction Générale change la table sans changer le
 * code. Une demande prend le plus haut niveau des critères qu'elle remplit.
 */
public enum CritereClassement {
    DEPASSEMENT("Au-delà du seuil de réallocation simple", CodeParametre.REALLOCATION_NIVEAU_DEPASSEMENT),
    STRUCTURES("Entre deux structures", CodeParametre.REALLOCATION_NIVEAU_STRUCTURES),
    INVESTISSEMENT("Touche l'investissement", CodeParametre.REALLOCATION_NIVEAU_INVESTISSEMENT),
    DETTE("Touche l'endettement", CodeParametre.REALLOCATION_NIVEAU_DETTE),
    SUBVENTION("Touche une subvention ou un financement extérieur", CodeParametre.REALLOCATION_NIVEAU_SUBVENTION),
    /** Constaté par l'analyse : aucune donnée de la ligne ne le dit. */
    PERFORMANCE("Touche le plan de performance (PPA)", CodeParametre.REALLOCATION_NIVEAU_PERFORMANCE),
    /** Constaté par l'analyse, comme le précédent. */
    EQUILIBRE("Touche l'équilibre général du budget", CodeParametre.REALLOCATION_NIVEAU_EQUILIBRE);

    private final String libelle;
    private final CodeParametre parametre;

    CritereClassement(String libelle, CodeParametre parametre) {
        this.libelle = libelle;
        this.parametre = parametre;
    }

    public String libelle() {
        return libelle;
    }

    /** Paramètre qui donne son niveau. */
    public CodeParametre parametre() {
        return parametre;
    }
}
