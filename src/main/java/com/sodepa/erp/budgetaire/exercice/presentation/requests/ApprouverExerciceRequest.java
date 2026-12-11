package com.sodepa.erp.budgetaire.exercice.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Formulaire multipart de {@code POST /api/budget/exercices/{annee}/init_approuver}.
 *
 * <p>Les trois champs sont obligatoires : un champ manquant est signalé sous
 * son nom, dans {@code errors}.</p>
 *
 * @param reference      numéro de la résolution du CA
 * @param dateResolution date de la résolution, au format ISO (2026-12-15)
 * @param document       résolution signée, en PDF
 */
public record ApprouverExerciceRequest(
        @Schema(example = "RES-CA-2026-12")
        @NotBlank(message = "Indiquez le numéro de la résolution.")
        @Size(max = 50, message = "Le numéro de la résolution ne dépasse pas 50 caractères.")
        String reference,

        @Schema(example = "2026-12-15")
        @NotNull(message = "Indiquez la date de la résolution.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateResolution,

        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez la résolution signée.")
        MultipartFile document
) {
}
