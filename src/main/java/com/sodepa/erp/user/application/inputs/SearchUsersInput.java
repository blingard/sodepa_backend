package com.sodepa.erp.user.application.inputs;

import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import org.springframework.data.domain.Pageable;

/**
 * Données d'entrée pour la recherche d'utilisateurs. {@code nature} absente :
 * comptes de toute nature.
 */
public record SearchUsersInput(
        String nom,
        String prenom,
        String email,
        String telephone,
        NatureCompte nature,
        Pageable pageable
) {
}
