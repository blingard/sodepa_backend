package com.sodepa.erp.budgetaire.depense.presentation.requests;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;
import java.util.UUID;

/** Montant porté sur une ligne, en FCFA entiers. */
public record ImputationRequest(@NotNull(message = "Choisissez la ligne budgétaire") UUID ligneId,
                                @NotNull(message = "Indiquez le montant") @Positive(message = "Le montant est positif")
                                Long montant) {

    public static List<ImputationLigne> versImputations(List<ImputationRequest> requetes) {
        return requetes == null ? List.of()
                : requetes.stream().map(r -> new ImputationLigne(r.ligneId(), r.montant())).toList();
    }
}
