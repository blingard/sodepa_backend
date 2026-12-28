package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;

import java.time.Instant;
import java.util.UUID;

/** Dépense attribuée, en attente de son bon d'engagement. */
public record PropositionOutput(UUID id, String module, UUID dossierId, String reference, String objet, String structure,
                                UUID visaId, ImputationOutput imputation, String beneficiaire, UUID fournisseurId,
                                String proposeParNom, Instant proposeLe) {
}
