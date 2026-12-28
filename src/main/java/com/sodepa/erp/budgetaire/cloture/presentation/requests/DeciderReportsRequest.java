package com.sodepa.erp.budgetaire.cloture.presentation.requests;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** @param motif obligatoire pour un refus */
public record DeciderReportsRequest(@NotEmpty(message = "Choisissez au moins un report") @Size(max = 100)
                                    List<@NotNull UUID> reportIds,
                                    @NotNull(message = "Indiquez votre décision") Boolean accepter,
                                    @Size(max = 1000) String motif) {
}
