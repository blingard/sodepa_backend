package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import org.springframework.data.domain.Pageable;

/**
 * Lignes d'une version du budget.
 *
 * @param modifiees seulement celles qu'une réallocation a touchées
 */
public record ListerLignesVersionInput(int annee, int rang, boolean modifiees, Pageable pageable) {
}
