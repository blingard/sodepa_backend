package com.sodepa.erp.budgetaire.importation.application.outputs;

import com.sodepa.erp.budgetaire.importation.infrastructure.entities.VersionBudgetLigneEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

/** Ligne d'une version, avec les codes du fichier. */
public record LigneVersionBudgetOutput(int ligneFichier, String structureCode, String elementCode, String natureCode,
                                       String sourceCode, SectionBudgetaire section, SensBudgetaire sens, long credit,
                                       String commentaire) {

    public static LigneVersionBudgetOutput depuis(VersionBudgetLigneEntity l) {
        return new LigneVersionBudgetOutput(l.getLigneFichier(), l.getStructureCode(), l.getElementCode(),
                l.getNatureCode(), l.getSourceCode(), l.getSection(), l.getSens(), l.getCredit(), l.getCommentaire());
    }
}
