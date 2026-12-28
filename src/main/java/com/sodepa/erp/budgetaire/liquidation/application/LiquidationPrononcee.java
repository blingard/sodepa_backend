package com.sodepa.erp.budgetaire.liquidation.application;

import java.util.UUID;

/**
 * Publié dans la transaction de la liquidation, pour la Comptabilité et la
 * Trésorerie (US-BUD-214, US-BUD-243).
 */
public record LiquidationPrononcee(UUID liquidationId, String numero, UUID engagementId, String engagementNumero,
                                   String referenceFacture, long montant) {
}
