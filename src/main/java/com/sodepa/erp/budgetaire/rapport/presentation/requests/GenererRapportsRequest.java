package com.sodepa.erp.budgetaire.rapport.presentation.requests;

import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Rapport et période à générer : un mois, ou un trimestre de 1 à 4. */
public record GenererRapportsRequest(@NotNull(message = "Indiquez le rapport") TypeRapport type,
                                     @NotNull(message = "Indiquez l'année") Integer annee,
                                     @NotNull(message = "Indiquez la période") @Min(1) @Max(12) Integer periode) {
}
