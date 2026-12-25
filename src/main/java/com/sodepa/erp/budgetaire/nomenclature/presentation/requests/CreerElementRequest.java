package com.sodepa.erp.budgetaire.nomenclature.presentation.requests;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/**
 * Corps de {@code POST /api/budget/nomenclature/init_create}.
 *
 * <p>Les règles de rattachement sont contrôlées par l'adaptateur, qui rend un
 * code d'erreur stable pour chaque refus. Le code de l'élément est attribué
 * par le système à la création réelle, d'après son rang sous son parent.</p>
 *
 * @param niveau        {@code PROGRAMME}, {@code ACTION}, {@code ACTIVITE} ou {@code TACHE}
 * @param libelle       libellé
 * @param description   description facultative
 * @param parentId      élément du niveau juste au-dessus ; absent pour un programme
 * @param responsableId utilisateur responsable ; obligatoire pour un programme
 * @param indicateurs   indicateurs et cibles, facultatifs
 * @param motifDoublon  pourquoi maintenir la création quand un élément de même libellé existe ou attend sous le
 *                      même parent
 */
public record CreerElementRequest(
        @Schema(example = "PROGRAMME")
        @NotNull(message = "Indiquez le niveau de l'élément.")
        NiveauProgrammatique niveau,
        @Schema(example = "Production animale")
        @NotBlank(message = "Indiquez le libellé de l'élément.")
        @Size(max = 255, message = "Le libellé ne doit pas dépasser 255 caractères.")
        String libelle,
        @Size(max = 1000, message = "La description ne doit pas dépasser 1 000 caractères.")
        String description,
        UUID parentId,
        UUID responsableId,
        List<IndicateurRequest> indicateurs,
        @Size(max = 1000, message = "Le motif ne doit pas dépasser 1 000 caractères.")
        String motifDoublon
) {
}
