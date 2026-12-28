package com.sodepa.erp.budgetaire.paiement.presentation.requests;

import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** Paiement fait par la Trésorerie. */
public record ConstaterPaiementRequest(@NotBlank(message = "Indiquez la clé du paiement") @Size(max = 150) String cle,
                                       @NotBlank(message = "Indiquez le numéro du bon d'engagement") @Size(max = 60)
                                       String engagement,
                                       @NotNull(message = "Indiquez le montant") @Positive(message = "Le montant est positif")
                                       Long montant, LocalDate datePaiement,
                                       @NotNull(message = "Indiquez le mode de paiement") ModePaiement mode,
                                       @NotBlank(message = "Indiquez la référence du paiement") @Size(max = 100)
                                       String reference) {
}
