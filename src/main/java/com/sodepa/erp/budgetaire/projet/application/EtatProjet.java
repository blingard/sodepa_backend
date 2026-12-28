package com.sodepa.erp.budgetaire.projet.application;

/** Circuit d'un projet de budget (US-BUD-510 à US-BUD-512). */
public enum EtatProjet {
    /** Propositions additionnées, débats ouverts. */
    CONSOLIDE("Consolidé"),
    /** Débats clos : chaque ligne a son montant retenu. */
    ARBITRE("Arbitré"),
    VALIDE_GROUPE("Validé par le groupe de travail"),
    /** Validé en interne : ses lignes sont celles de l'exercice. */
    VALIDE_DG("Validé par le Directeur Général"),
    /** Une consolidation plus récente l'a remplacé. */
    REMPLACE("Remplacé");

    private final String libelle;

    EtatProjet(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    public boolean enDebat() {
        return this == CONSOLIDE || this == ARBITRE;
    }
}
