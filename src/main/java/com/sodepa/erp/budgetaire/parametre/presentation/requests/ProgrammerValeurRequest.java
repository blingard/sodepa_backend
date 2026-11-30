package com.sodepa.erp.budgetaire.parametre.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Corps de {@code POST /api/budget/parametres/{code}/init_programmer}.
 *
 * <p>Ce qui dépend du paramètre (unité, date future, ordre des seuils) est
 * contrôlé par l'adaptateur, qui rend un code d'erreur stable.</p>
 *
 * @param valeur        nouvelle valeur, dans l'unité du paramètre (FCFA, %, jours…)
 * @param dateEffet     date à partir de laquelle elle s'applique, postérieure à aujourd'hui
 * @param acteReference note de service ou décision qui la fonde
 */
public record ProgrammerValeurRequest(
        @NotNull(message = "Indiquez la nouvelle valeur.")
        BigDecimal valeur,
        @NotNull(message = "Indiquez la date d'effet.")
        LocalDate dateEffet,
        @NotBlank(message = "Citez la note de service ou la décision qui fonde la nouvelle valeur.")
        @Size(max = 500, message = "La référence de l'acte ne doit pas dépasser 500 caractères.")
        String acteReference
) {
}
