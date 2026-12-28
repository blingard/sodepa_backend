package com.sodepa.erp.budgetaire.visa.application.inputs;

import java.util.UUID;

/** Refus, libération ou abandon, avec son motif. */
public record DecisionVisaInput(UUID visaId, String motif) {
}
