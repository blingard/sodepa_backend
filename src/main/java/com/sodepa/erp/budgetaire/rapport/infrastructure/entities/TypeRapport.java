package com.sodepa.erp.budgetaire.rapport.infrastructure.entities;

/** Rapports que la procédure demande (F-BUD-020). */
public enum TypeRapport {
    /** Rapport d'activité budgétaire d'une structure, remis au plus tard le 5 (US-BUD-404). */
    MENSUEL_UNITE("Rapport mensuel d'unité", false),
    /** Rapport consolidé de la SODEPA, remis au plus tard le 10 (US-BUD-405). */
    MENSUEL_SODEPA("Rapport mensuel de la SODEPA", false),
    /** Exécution financière et indicateurs du plan de performance (US-BUD-406). */
    TRIMESTRIEL("Rapport trimestriel de performance", true);

    private final String libelle;
    private final boolean trimestriel;

    TypeRapport(String libelle, boolean trimestriel) {
        this.libelle = libelle;
        this.trimestriel = trimestriel;
    }

    public String libelle() {
        return libelle;
    }

    public boolean trimestriel() {
        return trimestriel;
    }
}
