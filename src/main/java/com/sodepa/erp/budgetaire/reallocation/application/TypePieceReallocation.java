package com.sodepa.erp.budgetaire.reallocation.application;

/** Pièces du dossier de réallocation ([PB] III 3 d). */
public enum TypePieceReallocation {
    JUSTIFICATIF("Pièce justificative"),
    NOTE_TECHNIQUE("Note technique et financière"),
    COMPLEMENT("Complément du demandeur"),
    AVIS_COMITE("Procès-verbal du comité"),
    DECISION("Décision interne"),
    RESOLUTION_CA("Résolution du Conseil d'Administration"),
    COURRIER_TUTELLE("Courrier à la tutelle"),
    REPONSE_TUTELLE("Réponse de la tutelle");

    private final String libelle;

    TypePieceReallocation(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
