package com.sodepa.erp.budgetaire.engagement.application;

/** Pièces d'un bon d'engagement et de sa liquidation (F-BUD-012). */
public enum TypePiece {
    EXPRESSION_BESOIN("Expression de besoin"),
    ATTESTATION_CARENCE("Attestation de carence"),
    DEMANDE_ACQUISITION("Demande d'acquisition visée"),
    PRO_FORMA("Facture pro forma"),
    NOTE_SELECTION("Note de sélection"),
    RAPPORT_COMITE_SELECTION("Rapport du comité de sélection"),
    DOSSIER_FISCAL("Dossier fiscal"),
    ATTESTATION_ARMP("Attestation ARMP"),
    TDR("Termes de référence"),
    ORDRE_MISSION("Ordre de mission"),
    FICHE_ENTRETIEN("Fiche d'entretien"),
    DIAGNOSTIC("Diagnostic de la Brigade de Maintenance"),
    CONTRAT("Contrat, bail ou convention"),
    DECISION("Décision signée"),
    ETAT_RECAPITULATIF("État récapitulatif"),
    ETAT_PAIE("État de paie signé"),
    DEMANDE_REAPPROVISIONNEMENT("Demande de réapprovisionnement"),
    FACTURE("Facture définitive"),
    SERVICE_FAIT("Bordereau de livraison ou attestation de service fait"),
    PV_RECEPTION("Procès-verbal de réception"),
    JUSTIFICATIFS("Pièces justificatives"),
    /** Bon signé à la main, pendant la transition (H-13). */
    BON_SIGNE("Bon signé à la main"),
    AUTRE("Autre pièce");

    private final String libelle;

    TypePiece(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
