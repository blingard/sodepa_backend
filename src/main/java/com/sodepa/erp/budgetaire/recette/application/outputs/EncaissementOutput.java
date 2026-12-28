package com.sodepa.erp.budgetaire.recette.application.outputs;

import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.LieuEncaissement;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Encaissement et son imputation.
 *
 * @param nature              nature reconnue, ou telle que la Trésorerie l'a écrite
 * @param motifAttente        pourquoi l'encaissement attend une ligne
 * @param auDelaDesPrevisions la ligne imputée a dépassé sa prévision
 */
public record EncaissementOutput(UUID id, long montant, LocalDate dateEncaissement, LieuEncaissement lieu,
                                 String lieuLibelle, String reference, String payeur, UUID structureId, String structure,
                                 UUID natureId, String nature, EtatEncaissement etat, String etatLibelle,
                                 String motifAttente, UUID ligneId, String ligneReference, String ligneLibelle,
                                 boolean auDelaDesPrevisions, String constateParNom, Instant constateLe,
                                 String imputeParNom, Instant imputeLe, String motifAnnulation) {
}
