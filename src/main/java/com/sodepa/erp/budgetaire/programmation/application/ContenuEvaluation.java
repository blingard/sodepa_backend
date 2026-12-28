package com.sodepa.erp.budgetaire.programmation.application;

import com.sodepa.erp.budgetaire.rapport.application.ContenuRapport.ExecutionDepenses;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Chiffres du rapport d'évaluation, les mêmes à l'écran, dans l'export et dans
 * la copie figée au dépôt.
 *
 * @param annee     exercice évalué
 * @param arreteAu  dernier jour pris en compte
 */
public record ContenuEvaluation(int annee, LocalDate arreteAu, ExecutionDepenses total,
                                List<ProgrammeEvalue> programmes) {

    public record ProgrammeEvalue(UUID programmeId, String code, String libelle, ExecutionDepenses depenses,
                                  List<IndicateurEvalue> indicateurs) {
    }

    /** @param trimestre dernier trimestre renseigné ; nul si l'indicateur ne l'a jamais été */
    public record IndicateurEvalue(String element, String libelle, String unite, BigDecimal cible, BigDecimal valeur,
                                   BigDecimal taux, Integer trimestre) {
    }
}
