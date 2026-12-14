package com.sodepa.erp.workflow.presentation.requests;

import jakarta.validation.constraints.Size;

/**
 * Duplication d'un circuit.
 *
 * @param intitule intitulé de la copie ; absent, celui du modèle suivi de « (copie) »
 */
public record DupliquerCircuitRequest(@Size(max = 150) String intitule) {
}
