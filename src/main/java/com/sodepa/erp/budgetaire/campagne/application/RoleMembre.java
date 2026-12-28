package com.sodepa.erp.budgetaire.campagne.application;

/** Rôle dans le groupe de travail ; le président et le secrétaire en rendent les décisions dans l'ERP. */
public enum RoleMembre {
    PRESIDENT("Président"),
    SECRETAIRE("Secrétaire"),
    MEMBRE("Membre");

    private final String libelle;

    RoleMembre(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
