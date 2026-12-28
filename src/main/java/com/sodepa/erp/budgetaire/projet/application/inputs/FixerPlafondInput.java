package com.sodepa.erp.budgetaire.projet.application.inputs;

import java.util.UUID;

/** @param montant nul pour retirer le plafond */
public record FixerPlafondInput(Integer annee, UUID programmeId, UUID structureId, Long montant) {
}
