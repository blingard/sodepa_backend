package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Décision interne du Directeur Général, et résolution du CA au niveau 3.
 *
 * @param justification celle de la mesure conservatoire ; nulle sinon
 */
public record DecisionReallocationOutput(String numero, String decideeParNom, Instant decideeLe,
                                         boolean mesureConservatoire, String justification, String resolutionReference,
                                         LocalDate resolutionDate) {
}
