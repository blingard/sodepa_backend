package com.sodepa.erp.budgetaire.visa.infrastructure.entities;

/**
 * Usage du véhicule réparé : il décide de qui initie le dossier (US-BUD-218),
 * le comptable-matières pour un véhicule de service, le logisticien pour un
 * véhicule commercial.
 */
public enum UsageVehicule {
    SERVICE("Comptable-matières"),
    COMMERCIAL("Logisticien");

    private final String initiateur;

    UsageVehicule(String initiateur) {
        this.initiateur = initiateur;
    }

    public String initiateur() {
        return initiateur;
    }
}
