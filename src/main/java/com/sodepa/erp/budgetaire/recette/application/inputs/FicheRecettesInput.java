package com.sodepa.erp.budgetaire.recette.application.inputs;

import java.util.UUID;

public record FicheRecettesInput(Integer annee, Integer mois, UUID structureId) {
}
