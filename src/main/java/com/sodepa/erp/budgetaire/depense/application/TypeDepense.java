package com.sodepa.erp.budgetaire.depense.application;

/**
 * Type d'une dépense : il décide de son circuit, de son support et de ses
 * pièces (F-BUD-012, F-BUD-015).
 */
public enum TypeDepense {
    /** Achat de biens ou de services, à partir d'une demande d'acquisition visée. */
    ACQUISITION("Acquisition", true, false, true),
    /** Lettre commande ou marché déjà signé par le DG (US-BUD-212). */
    MARCHE("Lettre commande ou marché", false, false, true),
    /** Mission, à partir de ses TDR ; une avance est réglée à la signature (US-BUD-217). */
    MISSION("Mission", true, false, false),
    /** Réparation d'un véhicule, autorisée par le DG après le visa (US-BUD-218). */
    REPARATION_VEHICULE("Réparation de véhicule", true, true, true),
    /** Étude ou consultant, autorisé par le DG après le visa (US-BUD-219). */
    ETUDE("Étude ou consultant", true, true, true),
    FORMATION("Formation", false, false, false),
    FOIRE("Foire ou cérémonie", false, false, false),
    OBSEQUES("Obsèques", false, false, false),
    /** Contrat, bail, convention ou décision qui engage sans demande préalable (US-BUD-204). */
    CONTRAT("Contrat, bail ou convention", false, false, false),
    /** Masse salariale du mois, engagée après la signature des états (US-BUD-221). */
    PAIE("Paie", false, false, false),
    /** Réapprovisionnement de la caisse B (US-BUD-222). */
    CAISSE_B("Réapprovisionnement de la caisse B", false, false, false);

    private final String libelle;
    private final boolean visaPrealable;
    private final boolean autorisationDg;
    private final boolean supportSelonMontant;

    TypeDepense(String libelle, boolean visaPrealable, boolean autorisationDg, boolean supportSelonMontant) {
        this.libelle = libelle;
        this.visaPrealable = visaPrealable;
        this.autorisationDg = autorisationDg;
        this.supportSelonMontant = supportSelonMontant;
    }

    public String libelle() {
        return libelle;
    }

    /** Le crédit doit avoir été mis de côté par un visa avant l'engagement. */
    public boolean visaPrealable() {
        return visaPrealable;
    }

    /** Le DG autorise la dépense entre le visa et le bon d'engagement. */
    public boolean autorisationDg() {
        return autorisationDg;
    }

    /** Bon de commande, lettre commande ou marché selon la tranche du montant (RG-BUD-006, 007). */
    public boolean supportSelonMontant() {
        return supportSelonMontant;
    }
}
