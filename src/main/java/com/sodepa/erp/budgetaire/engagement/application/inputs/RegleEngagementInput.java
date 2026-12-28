package com.sodepa.erp.budgetaire.engagement.application.inputs;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;

import java.util.UUID;

/** Dépense envisagée, dont on demande le support, le circuit et les pièces. */
public record RegleEngagementInput(TypeDepense typeDepense, UUID structureId, long montant) {
}
