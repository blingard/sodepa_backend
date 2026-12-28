package com.sodepa.erp.budgetaire.ecart.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/** Formulaire multipart : la cause d'un écart et ses justificatifs. */
public record ExpliquerEcartRequest(@NotNull(message = "Indiquez l'année") Integer annee,
                                    @NotNull(message = "Indiquez le mois") Integer mois,
                                    @NotNull(message = "Indiquez la ligne") UUID ligneId,
                                    @NotBlank(message = "Indiquez la cause de l'écart") @Size(max = 2000) String cause,
                                    List<MultipartFile> pieces) {
}
