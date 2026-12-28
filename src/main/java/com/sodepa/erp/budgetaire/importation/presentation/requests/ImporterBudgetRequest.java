package com.sodepa.erp.budgetaire.importation.presentation.requests;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/** Formulaire multipart d'analyse ou de soumission d'un budget. */
public record ImporterBudgetRequest(
        @NotNull(message = "Choisissez l'exercice du budget.")
        UUID exerciceId,

        @Schema(type = "string", format = "binary")
        @NotNull(message = "Joignez le classeur du budget.")
        MultipartFile fichier,

        @Size(max = 1000, message = "Le commentaire ne dépasse pas 1000 caractères.")
        String commentaire
) {
}
