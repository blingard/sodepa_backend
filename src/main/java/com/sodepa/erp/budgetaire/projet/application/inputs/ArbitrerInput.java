package com.sodepa.erp.budgetaire.projet.application.inputs;

import java.util.UUID;

/** Montant ramené aux moyens disponibles, et pourquoi. */
public record ArbitrerInput(Integer annee, int numero, UUID ligneId, Long montant, String commentaire) {
}
