package com.sodepa.erp.budgetaire.recette.application.inputs;

import java.util.UUID;

public record AnnulerEncaissementInput(UUID encaissementId, String motif) {
}
