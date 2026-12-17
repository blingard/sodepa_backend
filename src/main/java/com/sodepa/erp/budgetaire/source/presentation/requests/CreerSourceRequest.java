package com.sodepa.erp.budgetaire.source.presentation.requests;

import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Corps de {@code POST /api/budget/sources-financement/init_create}. Le code
 * ({@code SF-AAAA-NNNN}) est attribué par le système à la création réelle.
 *
 * @param libelle      libellé
 * @param type         {@code RESSOURCES_PROPRES}, {@code SUBVENTION} ou {@code PARTENAIRE}
 * @param bailleur     partenaire ou bailleur ; obligatoire pour un partenaire
 * @param motifDoublon pourquoi maintenir la création quand une source de même libellé existe ou attend sa validation
 */
public record CreerSourceRequest(
        @Schema(example = "Ressources propres")
        @NotBlank(message = "Indiquez le libellé de la source.")
        @Size(max = 255, message = "Le libellé ne doit pas dépasser 255 caractères.")
        String libelle,
        @Schema(example = "RESSOURCES_PROPRES")
        @NotNull(message = "Indiquez le type de la source.")
        TypeSourceFinancement type,
        @Size(max = 255, message = "Le nom du bailleur ne doit pas dépasser 255 caractères.")
        String bailleur,
        @Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.")
        String motifDoublon
) {
}
