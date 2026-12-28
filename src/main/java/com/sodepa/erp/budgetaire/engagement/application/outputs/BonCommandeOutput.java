package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Bon de commande.
 *
 * @param enRetard  délai d'exécution dépassé : le fournisseur peut être mis en demeure
 * @param annulable délai de mise en demeure dépassé : le bon peut être annulé (RG-BUD-036)
 */
public record BonCommandeOutput(UUID id, String numero, UUID engagementId, String engagementNumero, String structure,
                                String beneficiaire, String objet, long montant, EtatBonCommande etat,
                                LocalDate signeLe, LocalDate echeance, LocalDate miseEnDemeureLe,
                                LocalDate echeanceDemeure, LocalDate annuleLe, String annuleParNom, String motif,
                                boolean enRetard, boolean annulable) {
}
