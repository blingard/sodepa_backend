package com.sodepa.erp.budgetaire.programmation.application.inputs;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** @param activites remplace tout le contenu du CDMT */
public record ReviserCdmtInput(Integer annee, UUID programmeId, List<ActiviteCdmtSaisie> activites) {

    /** @param montants un par année, dans l'ordre ; nul s'il reste à saisir */
    public record ActiviteCdmtSaisie(UUID activiteId, List<Long> montants, List<IndicateurTriennalSaisi> indicateurs) {
    }

    /** @param cibles une par année, dans l'ordre ; nulle si elle reste à saisir */
    public record IndicateurTriennalSaisi(String libelle, String unite, List<BigDecimal> cibles) {
    }
}
