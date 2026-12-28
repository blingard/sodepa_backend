package com.sodepa.erp.budgetaire.liquidation.presentation.requests;

import com.sodepa.erp.budgetaire.depense.presentation.requests.ImputationRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Facture à liquider ; une proposition des Achats fournit déjà sa référence et son montant. */
public record LiquiderRequest(UUID propositionId, @Size(max = 100) String referenceFacture, LocalDate dateFacture,
                              @Positive(message = "Le montant est positif") Long montantFacture, boolean definitive,
                              @Valid List<ImputationRequest> imputations) {
}
