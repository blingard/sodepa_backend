package com.sodepa.erp.budgetaire.engagement.application;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Publié dans la transaction de la dernière signature : l'avance d'une mission,
 * le solde d'une facture complétée et le dossier d'achat en découlent.
 *
 * @param signeLe        date transmise au Service des Marchés
 * @param bonCommande    numéro du bon de commande généré, ou {@code null}
 */
public record EngagementSigne(UUID engagementId, String numero, String dossierModule, UUID dossierId, LocalDate signeLe,
                              String bonCommande) {
}
