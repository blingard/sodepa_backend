package com.sodepa.erp.budgetaire.projet.application.inputs;

import java.util.UUID;

/** Désigne une ligne d'un projet. */
public record LigneProjetInput(Integer annee, int numero, UUID ligneId) {
}
