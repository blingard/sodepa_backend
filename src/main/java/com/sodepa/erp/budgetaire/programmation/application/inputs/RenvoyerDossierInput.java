package com.sodepa.erp.budgetaire.programmation.application.inputs;

import java.util.UUID;

/** Renvoi motivé du dossier d'un programme. */
public record RenvoyerDossierInput(Integer annee, UUID programmeId, String motif) {
}
