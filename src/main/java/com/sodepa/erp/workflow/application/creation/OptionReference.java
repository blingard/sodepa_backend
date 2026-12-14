package com.sodepa.erp.workflow.application.creation;

/** Une entité proposée dans une liste avec recherche. */
public record OptionReference(String id, String code, String libelle) {

    /** Ce que retient un champ qui désigne cette entité. */
    public String valeur(ReferenceCible.Cle cle) {
        return cle == ReferenceCible.Cle.CODE ? code : id;
    }
}
