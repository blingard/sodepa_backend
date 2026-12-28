package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.CircuitSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Fiche d'un bon d'engagement.
 *
 * @param obstacles   ce qui empêche encore de le transmettre à la signature ; vide s'il est prêt
 * @param aDecider    l'utilisateur connecté peut viser, signer ou refuser à cette étape
 * @param complements bons établis pour couvrir une facture plus élevée (US-BUD-215)
 */
public record EngagementDetailOutput(EngagementOutput engagement, TrancheAchat tranche, String trancheLibelle,
                                     CircuitSignature circuit, List<EtapeSignature> etapes, Long montantContrat,
                                     UUID visaId, List<ImputationOutput> imputations,
                                     List<PieceExigeeOutput> piecesExigees, List<PieceOutput> pieces,
                                     List<ControleOutput> controles, List<SignatureOutput> signatures,
                                     List<RepriseOutput> reprises, BonCommandeOutput bonCommande,
                                     List<EngagementOutput> complements, String motifRefus, String signeParNom,
                                     String annuleParNom, Instant annuleLe, String motifAnnulation,
                                     Instant transmisFinancesLe, List<String> obstacles, boolean aDecider) {
}
