package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;

import java.time.Instant;
import java.util.UUID;

/**
 * Bon d'engagement, tel qu'une liste l'affiche.
 *
 * @param montantNet     montant engagé après réductions
 * @param resteALiquider engagé et pas encore liquidé
 * @param resteAPayer    liquidé et pas encore payé
 */
public record EngagementOutput(UUID id, String numero, UUID exerciceId, int annee, UUID structureId, String structure,
                               TypeDepense typeDepense, String typeDepenseLibelle, SupportCommande support,
                               String supportLibelle, String referencePiece, String objet, String beneficiaire,
                               long montant, long montantNet, long montantLiquide, long montantPaye,
                               long resteALiquider, long resteAPayer, EtatEngagement etat, String etatLibelle,
                               EtapeSignature etape, String etapeLibelle, String etabliPar, String etabliParNom,
                               Instant etabliLe, Instant signeLe, UUID engagementInitialId, String dossierModule,
                               UUID dossierId, String periode) {
}
