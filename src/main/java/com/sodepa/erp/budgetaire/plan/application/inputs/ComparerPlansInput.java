package com.sodepa.erp.budgetaire.plan.application.inputs;

import java.util.UUID;

/**
 * Comparaison de deux versions du plan de codification.
 *
 * @param de version de départ
 * @param a  version d'arrivée ; {@code null} pour la nomenclature telle qu'elle est aujourd'hui
 */
public record ComparerPlansInput(UUID de, UUID a) {
}
