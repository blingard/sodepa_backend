package com.sodepa.erp.budgetaire.engagement.presentation.requests;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AjouterPointControleRequest(@NotNull(message = "Choisissez le type de dépense") TypeDepense typeDepense,
                                          @NotBlank(message = "Indiquez ce qu'il faut contrôler") @Size(max = 255)
                                          String libelle) {
}
