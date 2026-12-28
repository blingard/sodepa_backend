package com.sodepa.erp.budgetaire.programmation.application.outputs;

import java.util.UUID;

/** @param responsable chef de programme */
public record ProgrammeOutput(UUID id, String code, String libelle, String responsable) {
}
