package com.sodepa.erp.organigramme.application.inputs;

import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import lombok.Builder;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO / Requête) pour l'opération `CreerUniteInput` dans l'ERP SODEPA.
 * Encapsule les paramètres requis avec leurs règles de validation. Le code
 * ({@code UO-AAAA-NNNN}) est attribué à la création réelle.
 */
@com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
@Builder
public record CreerUniteInput(
        String intitule,
        TypeUniteOrganisationnelle typeUnite,
        UUID typeStructureId,
        UUID parentId,
        String localisation,
        LocalDate dateCreation,
        /* Pourquoi maintenir la création quand une unité de même intitulé existe sous le même parent. */
        String motifDoublon
) {}
