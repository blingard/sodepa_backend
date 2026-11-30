package com.sodepa.erp.budgetaire.ligne.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/**
 * Corps de {@code POST /api/budget/lignes/init_create}.
 *
 * @param exerciceId    exercice en préparation
 * @param structureId   structure budgétaire
 * @param elementId     élément de la nomenclature, sans enfant actif
 * @param natureId      nature
 * @param sourceId      source de financement ; obligatoire pour une nature de dépense
 * @param creditInitial crédit en FCFA, entier positif ou nul
 */
public record CreerLigneRequest(
        @NotNull(message = "Indiquez l'exercice de la ligne.")
        UUID exerciceId,
        @NotNull(message = "Indiquez la structure de la ligne.")
        UUID structureId,
        @NotNull(message = "Indiquez l'élément de la nomenclature.")
        UUID elementId,
        @NotNull(message = "Indiquez la nature de la ligne.")
        UUID natureId,
        UUID sourceId,
        @Schema(example = "10000000")
        @NotNull(message = "Indiquez le crédit de la ligne.")
        @PositiveOrZero(message = "Le crédit est un montant positif ou nul.")
        @Max(value = 1_000_000_000_000L, message = "Le crédit doit rester inférieur à mille milliards de FCFA.")
        Long creditInitial
) {
}
