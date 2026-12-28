package com.sodepa.erp.budgetaire.transitoire.presentation.requests;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

public record AutoriserRegimeTransitoireRequest(
        @NotBlank(message = "La référence de l'acte est obligatoire") @Size(max = 100) String referenceActe,
        @Size(max = 1000) String motif,
        @NotEmpty(message = "Choisissez au moins une nature obligatoire") Set<@NotNull UUID> natures) {
}
