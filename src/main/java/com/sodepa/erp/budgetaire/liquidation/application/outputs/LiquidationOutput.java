package com.sodepa.erp.budgetaire.liquidation.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Liquidation d'un bon d'engagement.
 *
 * @param montantEnAttente écart de la facture que le bon ne couvre pas
 * @param motifAttente     où en est l'écart : complément à établir, à signer, ou crédit insuffisant
 * @param complementAEtablir un bon complémentaire peut être établi maintenant
 * @param ecriturePiece     pièce comptable qui constate la dépense, une fois validée
 * @param piecesExigees    pièces à joindre pour la prononcer, si elle n'est que proposée
 */
public record LiquidationOutput(UUID id, String numero, UUID engagementId, String engagementNumero, String structure,
                                String objet, String beneficiaire, TypeLiquidation type, String typeLibelle,
                                EtatLiquidation etat, String referenceFacture, LocalDate dateFacture,
                                long montantFacture, long montant, long montantEnAttente, String motifAttente,
                                boolean complementAEtablir, UUID complementId, String complementNumero,
                                boolean definitive, long resteAPayerDuBon, String proposeParNom, Instant proposeLe,
                                String prononceParNom, Instant prononceLe, String ecriturePiece, Instant rapprocheeLe, List<String> piecesExigees,
                                List<ImputationOutput> imputations, List<PieceOutput> pieces) {
}
