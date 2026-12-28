package com.sodepa.erp.budgetaire.paie.application.outputs;

/** @param dejaEngagee la paie du mois l'était déjà : rien n'a été engagé de plus */
public record ResultatPaieOutput(boolean dejaEngagee, PaieMoisOutput paie) {
}
