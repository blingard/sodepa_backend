package com.sodepa.erp.budgetaire.anomalie.infrastructure.entities;

public enum TypeAnomalie {
    /** La Trésorerie signale plus que ce qui est liquidé (US-BUD-216). */
    PAIEMENT_REFUSE("Paiement refusé"),
    /** Une écriture comptable n'a pas pu être rapprochée du budget (US-BUD-243). */
    ECRITURE_NON_RAPPROCHEE("Écriture non rapprochée"),
    /** Un dossier d'achat n'a pas pu suivre dans le budget (US-BUD-242). */
    ACHAT_NON_SUIVI("Dossier d'achat non suivi");

    private final String libelle;

    TypeAnomalie(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
