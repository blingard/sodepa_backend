package com.sodepa.erp.budgetaire.paiement.application.outputs;

import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record PaiementOutput(UUID id, UUID engagementId, String engagementNumero, long montant, LocalDate datePaiement,
                             ModePaiement mode, String reference, String constateParNom, Instant constateLe,
                             long resteAPayerDuBon) {
}
