package com.sodepa.erp.budgetaire.recette.presentation.requests;

import com.sodepa.erp.budgetaire.recette.infrastructure.entities.LieuEncaissement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Encaissement saisi à l'écran.
 *
 * @param nature nature écrite en clair quand aucune de la liste ne convient
 */
public record ConstaterEncaissementRequest(
        @NotBlank(message = "Indiquez la clé de l'encaissement") @Size(max = 150) String cle,
        @NotNull(message = "Indiquez la structure") UUID structureId,
        UUID natureId,
        @Size(max = 255) String nature,
        @NotNull(message = "Indiquez le montant") @Positive(message = "Le montant est positif") Long montant,
        LocalDate dateEncaissement,
        @NotNull(message = "Indiquez la caisse ou la banque") LieuEncaissement lieu,
        @NotBlank(message = "Indiquez la quittance ou le bordereau") @Size(max = 100) String reference,
        @Size(max = 255) String payeur) {
}
