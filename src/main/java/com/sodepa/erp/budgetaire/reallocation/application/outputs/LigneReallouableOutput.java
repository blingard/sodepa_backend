package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.util.UUID;

/**
 * Ligne proposée à la réallocation.
 *
 * @param disponible nul si la ligne est hors du périmètre de l'utilisateur : il la désigne sans en voir les montants
 */
public record LigneReallouableOutput(UUID id, String reference, String libelle, int annee, Long disponible) {
}
