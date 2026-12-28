package com.sodepa.erp.budgetaire.programmation.application.inputs;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** @param activites remplace les indicateurs de toutes les activités */
public record RedigerPerformanceInput(Integer annee, UUID programmeId, String strategie, String objectifs,
                                      String moyens, List<ActivitePerformanceSaisie> activites) {

    public record ActivitePerformanceSaisie(UUID activiteId, List<CibleActivite> indicateurs) {
    }

    public record CibleActivite(String libelle, String unite, BigDecimal cible) {
    }
}
