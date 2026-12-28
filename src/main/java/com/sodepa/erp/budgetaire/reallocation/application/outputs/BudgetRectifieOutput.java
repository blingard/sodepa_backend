package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.time.Instant;
import java.util.UUID;

/**
 * Version d'un budget exécutoire (RG-BUD-033).
 *
 * @param rang           0 pour le budget initial, puis un rang par réallocation exécutée
 * @param enVigueur      la dernière, la seule exécutoire
 * @param reallocationId demande qui l'a établie ; nulle pour le budget initial
 */
public record BudgetRectifieOutput(int rang, Instant etablieLe, String etablieParNom, boolean enVigueur,
                                  UUID reallocationId, String reallocationNumero, String objet, Long montant,
                                  String ligneSource, String ligneCible) {
}
