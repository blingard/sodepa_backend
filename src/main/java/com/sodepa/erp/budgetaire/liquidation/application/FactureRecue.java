package com.sodepa.erp.budgetaire.liquidation.application;

import java.time.LocalDate;
import java.util.UUID;

/**
 * À publier par un module quand la réception est signée et la facture
 * enregistrée (US-BUD-242) : la dépense est proposée à la liquidation de
 * l'ordonnateur, une fois la transaction du module validée. Un échec du budget
 * ne la défait pas, il se signale au chef du budget (RG-BUD-039).
 */
public record FactureRecue(String module, UUID dossierId, String dossierReference, String reference, LocalDate date,
                           long montant) {
}
