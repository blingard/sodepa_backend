package com.sodepa.erp.user.infrastructure.event;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/**
 * Payload d'une demande de création ou de modification de compte. Une création
 * donne toujours un compte hors employé (RG-HAB-003) ; aucune ne porte de
 * permissions (RG-HAB-007).
 */
public record UserEventInput(
        UUID id,
        String username,
        String nom,
        String prenom,
        String email,
        String photoProfile,
        Set<String> telephones,
        LocalDate finAcces,
        boolean actif,
        String userId
) {
}
