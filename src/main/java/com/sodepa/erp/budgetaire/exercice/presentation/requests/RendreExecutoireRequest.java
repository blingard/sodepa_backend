package com.sodepa.erp.budgetaire.exercice.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Formulaire multipart de {@code POST /api/budget/exercices/{annee}/rendre_executoire}.
 *
 * <p>Les trois champs sont obligatoires : un champ manquant est signalé sous
 * son nom, dans {@code errors}.</p>
 *
 * @param reference    numéro de la décision du Directeur Général
 * @param dateDecision date de la décision, au format ISO (2026-12-17)
 * @param document     décision signée, en PDF
 */
public record RendreExecutoireRequest(
        @Schema(example = "DG-2026-087")
        @NotBlank(message = "Indiquez le numéro de la décision.")
        @Size(max = 50, message = "Le numéro de la décision ne dépasse pas 50 caractères.")
        String reference,

        @Schema(example = "2026-12-17")
        @NotNull(message = "Indiquez la date de la décision.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateDecision,

        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez la décision signée.")
        MultipartFile document
) {
}
