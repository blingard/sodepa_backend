package com.sodepa.erp.budgetaire.caisse.application.outputs;

import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;

import java.util.List;
import java.util.UUID;

/**
 * Caisse B d'une structure.
 *
 * @param encours  fonds engagés et pas encore justifiés
 * @param possible réapprovisionnement encore possible sous le plafond
 * @param bons     réapprovisionnements qui restent à justifier
 */
public record CaisseOutput(UUID structureId, String structure, long plafond, long encours, long possible,
                           List<EngagementOutput> bons) {
}
