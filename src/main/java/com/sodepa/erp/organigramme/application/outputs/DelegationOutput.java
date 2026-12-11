package com.sodepa.erp.organigramme.application.outputs;

import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import lombok.Builder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Délégation de pouvoir telle que l'écran l'affiche.
 *
 * <p>{@code limiteNonAppliquee} : vrai quand la délégation porte un type
 * limité ou un plafond, que le calcul des droits n'applique pas encore (#227,
 * en attendant US-HAB-003). Une telle délégation transmet en réalité tous les
 * droits du poste du délégant : l'écran doit le dire.</p>
 */
@Builder
public record DelegationOutput(
        UUID id,
        UUID delegantId,
        String delegantNom,
        UUID delegataireId,
        String delegataireNom,
        TypeDelegation typeDelegation,
        BigDecimal plafondMontant,
        Instant dateDebut,
        Instant dateFin,
        StatutDelegation statut,
        boolean limiteNonAppliquee
) {}
