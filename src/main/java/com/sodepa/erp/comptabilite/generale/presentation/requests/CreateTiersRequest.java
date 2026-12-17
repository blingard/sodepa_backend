package com.sodepa.erp.comptabilite.generale.presentation.requests;

import com.sodepa.erp.utils.TypeTiers;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Création d'un tiers : c'est aussi le formulaire d'une étape de circuit qui
 * crée un tiers. Le code est attribué par le système à la création réelle.
 *
 * @param motifDoublon pourquoi maintenir la création quand un tiers de même raison sociale existe ou attend
 */
public record CreateTiersRequest(
        @NotBlank @Size(max = 255) String raisonSociale,
        @NotBlank @Size(max = 255) String adresse,
        @NotBlank @Size(max = 50) String telephone,
        @NotBlank @Email @Size(max = 100) String email,
        @NotNull TypeTiers typeTiers,
        @NotBlank String compteCollectifCode,
        @Size(max = 1000) String motifDoublon
) {}
