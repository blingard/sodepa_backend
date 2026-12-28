package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Bon d'engagement à établir : d'un visa, d'une tranche de marché à reprendre,
 * ou de la pièce qui oblige la SODEPA. Le numéro n'est pas demandé, le système
 * l'attribue (RG-BUD-028).
 */
public record EtablirEngagementRequest(UUID visaId, UUID repriseId, TypeDepense typeDepense,
                                       @Size(max = 100) String referencePiece, @Size(max = 500) String objet,
                                       @Size(max = 255) String beneficiaire, UUID fournisseurId,
                                       @NotEmpty(message = "Imputez la dépense sur au moins une ligne") @Valid
                                       List<ImputationRequest> imputations,
                                       @Positive(message = "Le montant est positif") Long montantContrat,
                                       @Valid List<RepriseRequest> reprises) {
}
