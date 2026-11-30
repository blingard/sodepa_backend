package com.sodepa.erp.budgetaire.ligne.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

/**
 * Corps de {@code POST /api/budget/lignes/{id}/init_update} : l'état voulu de
 * la source et du crédit. Renvoyer la valeur en vigueur de celui qui ne change
 * pas ; une source absente est retirée (recette seulement).
 *
 * @param sourceId      source de financement
 * @param creditInitial crédit en FCFA
 */
public record ModifierLigneRequest(
        UUID sourceId,
        @Schema(example = "12000000")
        @NotNull(message = "Indiquez le crédit de la ligne.")
        @PositiveOrZero(message = "Le crédit est un montant positif ou nul.")
        @Max(value = 1_000_000_000_000L, message = "Le crédit doit rester inférieur à mille milliards de FCFA.")
        Long creditInitial
) {
}
