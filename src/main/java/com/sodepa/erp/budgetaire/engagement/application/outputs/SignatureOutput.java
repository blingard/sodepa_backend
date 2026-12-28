package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.DecisionSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;

import java.time.Instant;

/** Visa, signature ou refus d'une étape. */
public record SignatureOutput(int cycle, EtapeSignature etape, String etapeLibelle, DecisionSignature decision,
                              String acteurNom, Instant le, String motif) {
}
