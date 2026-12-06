package com.sodepa.erp.user.application.outputs;

import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.utils.Permissions;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Sortie de données pour un utilisateur.
 */
public record UserOutput(
        UUID id,
        String username,
        String nom,
        String prenom,
        String email,
        String photoProfile,
        boolean actif,
        Set<String> telephones,
        Set<Permissions> permissions,
        NatureCompte natureCompte,
        LocalDate finAcces,
        boolean enCoursDeModification,
        boolean workflowEnCours,
        UUID workflowInstanceId,
        String workflowStatut,
        String workflowOperationType,
        List<String> piecesJointesWorkflow
) {
    public UserOutput(
            UUID id,
            String username,
            String nom,
            String prenom,
            String email,
            String photoProfile,
            boolean actif,
            Set<String> telephones,
            Set<Permissions> permissions,
            NatureCompte natureCompte,
            LocalDate finAcces
    ) {
        this(id, username, nom, prenom, email, photoProfile, actif, telephones, permissions, natureCompte, finAcces,
                false, false, null, null, null, null);
    }
}
