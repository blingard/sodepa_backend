package com.sodepa.erp.budgetaire.engagement.application.outputs;

import java.util.UUID;

/**
 * Part d'un marché à engager sur un exercice suivant (H-11).
 *
 * @param reprisParId bon établi l'année venue ; {@code null} tant qu'elle reste à engager
 */
public record RepriseOutput(UUID id, int annee, long montant, UUID engagementId, String engagementNumero, String objet,
                            String beneficiaire, String structure, UUID reprisParId) {
}
