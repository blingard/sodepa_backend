package com.sodepa.erp.budgetaire.engagement.application.inputs;

import java.util.UUID;

/** Correction d'un bon encore établi ; un montant se change par annulation et nouveau bon (H-10). */
public record CorrigerEngagementInput(UUID engagementId, String objet, String beneficiaire, UUID fournisseurId) {
}
