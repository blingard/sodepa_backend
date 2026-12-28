package com.sodepa.erp.budgetaire.paiement.application.inputs;

import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;

import java.time.LocalDate;

/**
 * Paiement signalé par la Trésorerie.
 *
 * @param cle        identifie le paiement ; la même clé renvoyée est sans effet
 * @param engagement numéro du bon payé, « BE-2027-NDOKAYO-0007 »
 */
public record ConstaterPaiementInput(String cle, String engagement, Long montant, LocalDate datePaiement,
                                     ModePaiement mode, String reference) {
}
