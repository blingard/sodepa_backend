package com.sodepa.erp.budgetaire.engagement.infrastructure.entities;

import com.sodepa.erp.utils.Permissions;

/**
 * Étape du circuit de signature. Chacune a sa permission : le profil décide de
 * qui la franchit, l'intérim ou la délégation la donne sans rien changer ici.
 */
public enum EtapeSignature {
    /** Transmission par le service qui a établi le bon : SB, ou CSAFC de l'unité. */
    SERVICE("Service du budget", Permissions.ETABLIR_BUDGET_ENGAGEMENT),
    SDFBM("Visa SDFBM", Permissions.VISER_BUDGET_ENGAGEMENT_SDFBM),
    DAF("Visa DAF", Permissions.VISER_BUDGET_ENGAGEMENT_DAF),
    DG("Signature DG", Permissions.SIGNER_BUDGET_ENGAGEMENT_DG),
    DUO("Signature du directeur d'unité", Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE);

    private final String libelle;
    private final Permissions permission;

    EtapeSignature(String libelle, Permissions permission) {
        this.libelle = libelle;
        this.permission = permission;
    }

    public String libelle() {
        return libelle;
    }

    public Permissions permission() {
        return permission;
    }
}
