package com.sodepa.erp.budgetaire.plan.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;

/**
 * Formulaire multipart de {@code POST /api/budget/plans-codification/init_import}.
 *
 * <p>Tous les champs sont obligatoires : un champ manquant est signalé sous
 * son nom, dans {@code errors}.</p>
 *
 * @param fichier       classeur au modèle de l'ERP
 * @param document      plan signé par le DG, en PDF
 * @param reference     référence de l'acte de signature
 * @param dateSignature date de signature, au format ISO
 * @param dateEffet     date d'effet de la version, au format ISO
 */
public record ImporterPlanRequest(
        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez le classeur du plan de codification.")
        MultipartFile fichier,

        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez le plan signé.")
        MultipartFile document,

        @Schema(example = "DG-2026-112")
        @NotBlank(message = "Indiquez la référence de signature.")
        @Size(max = 50, message = "La référence de signature ne dépasse pas 50 caractères.")
        String reference,

        @Schema(example = "2026-11-25")
        @NotNull(message = "Indiquez la date de signature.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateSignature,

        @Schema(example = "2027-01-01")
        @NotNull(message = "Indiquez la date d'effet.")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateEffet
) {
}
