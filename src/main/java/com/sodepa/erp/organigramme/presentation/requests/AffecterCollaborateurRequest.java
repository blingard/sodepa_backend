package com.sodepa.erp.organigramme.presentation.requests;

import com.sodepa.erp.organigramme.application.inputs.AffecterCollaborateurInput;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO / Requête) pour l'opération `AffecterCollaborateurRequest` dans l'ERP SODEPA.
 * Encapsule les paramètres requis avec leurs règles de validation.
 */
public record AffecterCollaborateurRequest(
        /** Employé affecté (RG-HAB-004) : jamais un compte. */
        @NotNull UUID employeId,
        @NotNull UUID posteId,
        @NotNull TypeAffectation typeAffectation,
        LocalDate dateDebut,
        LocalDate dateFin,
        String referenceDecision,
        @jakarta.validation.constraints.Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.") String motifDoublon
) {
    public AffecterCollaborateurInput toInput() {
        return AffecterCollaborateurInput.builder()
                .employeId(employeId)
                .posteId(posteId)
                .typeAffectation(typeAffectation)
                .dateDebut(dateDebut)
                .dateFin(dateFin)
                .referenceDecision(referenceDecision)
                .motifDoublon(motifDoublon)
                .build();
    }
}
