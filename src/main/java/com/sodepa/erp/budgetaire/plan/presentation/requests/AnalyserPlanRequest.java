package com.sodepa.erp.budgetaire.plan.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Formulaire multipart de {@code POST /api/budget/plans-codification/analyser}.
 *
 * @param fichier   classeur au modèle de l'ERP
 * @param dateEffet date d'effet envisagée, au format ISO ; à défaut, le 1er janvier suivant
 */
public record AnalyserPlanRequest(
        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez le classeur du plan de codification.")
        MultipartFile fichier,

        @Schema(example = "2027-01-01")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateEffet
) {
}
