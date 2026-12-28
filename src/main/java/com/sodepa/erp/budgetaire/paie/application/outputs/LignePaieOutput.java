package com.sodepa.erp.budgetaire.paie.application.outputs;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;

import java.util.UUID;

/** Ligne du budget qui porte une part de la paie, et le bon qui l'engage. */
public record LignePaieOutput(UUID ligneId, String reference, String structure, String nature, long montant,
                              long disponible, UUID engagementId, String engagementNumero, EtatEngagement etat,
                              String etatLibelle) {
}
