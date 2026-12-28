package com.sodepa.erp.budgetaire.programmation.application.inputs;

import java.util.UUID;

/** Désigne le dossier d'un programme dans une campagne. */
public record DossierProgrammeInput(Integer annee, UUID programmeId) {
}
