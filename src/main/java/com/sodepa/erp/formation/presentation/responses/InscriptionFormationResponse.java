package com.sodepa.erp.formation.presentation.responses;

import com.sodepa.erp.formation.infrastructure.entities.FormationParticipationEntity;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Inscription d'un agent à une action de formation, telle que la liste des
 * inscriptions la rend.
 */
public record InscriptionFormationResponse(
        UUID id,
        UUID actionId,
        String actionCode,
        String actionTheme,
        UUID employeId,
        String employeMatricule,
        String employeNom,
        BigDecimal noteEvaluationChaud,
        boolean attestationDelivree,
        String avisHierarchique
) {

    public static InscriptionFormationResponse fromEntity(FormationParticipationEntity p) {
        var action = p.getAction();
        var employe = p.getEmploye();
        return new InscriptionFormationResponse(
                p.getId(),
                action != null ? action.getId() : null,
                action != null ? action.getCode() : null,
                action != null ? action.getTheme() : null,
                employe != null ? employe.getId() : null,
                employe != null ? employe.getMatricule() : null,
                employe == null ? null
                        : (employe.getNom() + (employe.getPrenom() != null ? " " + employe.getPrenom() : "")).strip(),
                p.getNoteEvaluationChaud(),
                p.isAttestationDelivree(),
                p.getAvisHierarchique());
    }
}
