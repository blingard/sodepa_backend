package com.sodepa.erp.budgetaire.depense.application.outputs;

import java.util.UUID;

/**
 * Ligne imputée par une dépense.
 *
 * @param reference  codes « élément × nature »
 * @param disponible disponible actuel de la ligne, en FCFA
 */
public record ImputationOutput(UUID ligneId, String reference, String element, String nature, long montant,
                               long disponible) {
}
