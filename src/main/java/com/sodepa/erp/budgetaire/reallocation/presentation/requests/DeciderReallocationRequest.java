package com.sodepa.erp.budgetaire.reallocation.presentation.requests;

import com.sodepa.erp.budgetaire.reallocation.application.DecisionDg;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Décision du DG ; le commentaire est obligatoire pour un rejet ou un complément. */
public record DeciderReallocationRequest(@NotNull(message = "Indiquez la décision") DecisionDg decision,
                                         @Size(max = 2000) String commentaire) {
}
