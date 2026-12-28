package com.sodepa.erp.budgetaire.reallocation.application;

/**
 * Degré d'urgence d'une demande. Les cas exceptionnels sont ceux de la
 * procédure ([PB] III 3 b.3) : eux seuls ouvrent la mesure conservatoire.
 */
public enum DegreUrgence {
    NORMALE("Normale", false),
    ELEVEE("Élevée", false),
    PANNE_GRAVE("Panne grave d'un équipement stratégique", true),
    SANITAIRE("Urgence sanitaire", true),
    SECURITAIRE("Urgence sécuritaire", true),
    VETERINAIRE("Urgence vétérinaire", true),
    CONTINUITE_SERVICE("Continuité du service", true),
    DEPENSE_IMPREVUE("Dépense imprévue indispensable à l'exploitation", true),
    OBLIGATION_LEGALE("Obligation réglementaire ou judiciaire", true);

    private final String libelle;
    private final boolean exceptionnelle;

    DegreUrgence(String libelle, boolean exceptionnelle) {
        this.libelle = libelle;
        this.exceptionnelle = exceptionnelle;
    }

    public String libelle() {
        return libelle;
    }

    /** Le DG peut agir avant tout avis (RG-BUD-017). */
    public boolean exceptionnelle() {
        return exceptionnelle;
    }
}
