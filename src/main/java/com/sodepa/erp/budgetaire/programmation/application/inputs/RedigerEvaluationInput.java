package com.sodepa.erp.budgetaire.programmation.application.inputs;

import java.util.List;
import java.util.UUID;

/** Analyses à enregistrer ; celles des programmes absents de la liste ne changent pas. */
public record RedigerEvaluationInput(Integer annee, String synthese, List<Analyse> analyses) {

    /** @param analyse vide pour retirer celle du programme */
    public record Analyse(UUID programmeId, String analyse) {
    }
}
