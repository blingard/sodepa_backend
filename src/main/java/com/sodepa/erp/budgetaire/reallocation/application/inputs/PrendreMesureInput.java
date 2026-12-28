package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import java.util.UUID;

/** @param regularisationCa le DG demande la régularisation par le CA même si le niveau ne l'impose pas */
public record PrendreMesureInput(UUID reallocationId, String justification, boolean regularisationCa) {
}
