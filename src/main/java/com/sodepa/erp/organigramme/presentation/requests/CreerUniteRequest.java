package com.sodepa.erp.organigramme.presentation.requests;

import com.sodepa.erp.organigramme.application.inputs.CreerUniteInput;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO / Requête) pour l'opération `CreerUniteRequest` dans l'ERP SODEPA.
 * Encapsule les paramètres requis avec leurs règles de validation. Le code
 * ({@code UO-AAAA-NNNN}) est attribué par le système à la création réelle ;
 * {@code motifDoublon} maintient la création quand une unité de même intitulé
 * existe sous le même parent.
 */
public record CreerUniteRequest(
        @NotBlank @Size(max = 150) String intitule,
        @NotNull TypeUniteOrganisationnelle typeUnite,
        UUID typeStructureId,
        UUID parentId,
        @NotBlank @Size(max = 150) String localisation,
        LocalDate dateCreation,
        @Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.") String motifDoublon
) {
    public CreerUniteInput toInput() {
        return CreerUniteInput.builder()
                .intitule(intitule)
                .typeUnite(typeUnite)
                .typeStructureId(typeStructureId)
                .parentId(parentId)
                .localisation(localisation)
                .dateCreation(LocalDate.now())
                .motifDoublon(motifDoublon)
                .build();
    }
}
