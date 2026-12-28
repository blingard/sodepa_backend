package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.projet.application.PartieAnnexe;
import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;

import java.util.List;

/** @param rangees remplace tout le plan */
public record CompleterAnnexeInput(Integer annee, int numero, TypeAnnexe type, List<RangeeSaisie> rangees) {

    public record RangeeSaisie(PartieAnnexe partie, String libelle, List<Long> montants) {
    }
}
