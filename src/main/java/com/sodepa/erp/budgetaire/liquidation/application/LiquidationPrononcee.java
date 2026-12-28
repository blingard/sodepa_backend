package com.sodepa.erp.budgetaire.liquidation.application;

import java.util.UUID;

/**
 * Publié dans la transaction de la liquidation, pour les modules qui prennent
 * la suite : Comptabilité, Trésorerie, et celui du dossier d'origine.
 */
public record LiquidationPrononcee(UUID liquidationId, String numero, UUID engagementId, String engagementNumero,
                                   String dossierModule, UUID dossierId, String referenceFacture, long montant) {
}
