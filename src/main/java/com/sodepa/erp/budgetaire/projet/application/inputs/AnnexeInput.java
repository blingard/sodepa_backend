package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;

/** Désigne un plan annexé. */
public record AnnexeInput(Integer annee, int numero, TypeAnnexe type) {
}
