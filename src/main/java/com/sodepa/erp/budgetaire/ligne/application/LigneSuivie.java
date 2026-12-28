package com.sodepa.erp.budgetaire.ligne.application;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

import java.util.UUID;

/** Ligne d'un exercice, nommée pour un état : ses codes, ses libellés et sa structure. */
public record LigneSuivie(UUID id, UUID structureId, String structure, UUID elementId, String elementCode,
                          String elementLibelle, UUID natureId, String natureCode, String natureLibelle,
                          SensBudgetaire sens, long creditInitial) {

    /** « P01-A01-01-T01 × 6043 ». */
    public String reference() {
        return elementCode + " × " + natureCode;
    }

    public String libelle() {
        return elementLibelle + " / " + natureLibelle;
    }
}
