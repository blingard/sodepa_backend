package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import java.util.UUID;

/** Simulation : le niveau qu'aurait cette demande, soumise aujourd'hui. */
public record ClasserReallocationInput(UUID ligneSourceId, UUID ligneCibleId, Long montant) {
}
