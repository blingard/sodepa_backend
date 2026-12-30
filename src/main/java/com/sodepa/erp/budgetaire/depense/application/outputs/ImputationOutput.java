package com.sodepa.erp.budgetaire.depense.application.outputs;

import java.util.UUID;

/**
 * Ligne imputée par une dépense.
 *
 * @param reference  codes « élément × nature »
 * @param disponible disponible actuel de la ligne, en FCFA ; sous régime transitoire, reste de son plafond
 * @param transitoire le budget n'est pas exécutoire : la ligne se dépense dans la limite de son plafond
 */
public record ImputationOutput(UUID ligneId, String reference, String element, String nature, long montant,
                               long disponible, boolean transitoire) {
}
