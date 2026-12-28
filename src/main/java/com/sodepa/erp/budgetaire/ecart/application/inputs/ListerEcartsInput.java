package com.sodepa.erp.budgetaire.ecart.application.inputs;

import java.util.UUID;

public record ListerEcartsInput(Integer annee, Integer mois, UUID structureId) {
}
