package com.sodepa.erp.budgetaire.reallocation.application;

/** Niveau de décision d'une réallocation, donné par la table de décision (RG-BUD-018). */
public enum NiveauReallocation {
    NIVEAU_1("La DAF propose, le DG décide"),
    NIVEAU_2("La DAF propose, le comité donne son avis, le DG décide"),
    NIVEAU_3("Le DG soumet au Conseil d'Administration");

    private final String libelle;

    NiveauReallocation(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }

    public int numero() {
        return ordinal() + 1;
    }

    public static NiveauReallocation de(int numero) {
        return values()[numero - 1];
    }
}
