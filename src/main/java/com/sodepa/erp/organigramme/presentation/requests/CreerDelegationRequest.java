package com.sodepa.erp.organigramme.presentation.requests;

import com.sodepa.erp.organigramme.application.inputs.CreerDelegationInput;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO / Requête) pour l'opération `CreerDelegationRequest` dans l'ERP SODEPA.
 * Encapsule les paramètres requis avec leurs règles de validation.
 */
public record CreerDelegationRequest(
        @NotNull UUID delegantId,
        @NotNull UUID delegataireId,
        @NotNull TypeDelegation typeDelegation,
        BigDecimal plafondMontant,
        @NotNull Instant dateDebut,
        @NotNull Instant dateFin,
        @jakarta.validation.constraints.Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.") String motifDoublon
) {
    public CreerDelegationInput toInput() {
        return CreerDelegationInput.builder()
                .delegantId(delegantId)
                .delegataireId(delegataireId)
                .typeDelegation(typeDelegation)
                .plafondMontant(plafondMontant)
                .dateDebut(dateDebut)
                .dateFin(dateFin)
                .motifDoublon(motifDoublon)
                .build();
    }
}
