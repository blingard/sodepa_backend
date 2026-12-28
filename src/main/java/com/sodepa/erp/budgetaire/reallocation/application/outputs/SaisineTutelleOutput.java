package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import com.sodepa.erp.budgetaire.reallocation.application.Tutelle;

import java.time.LocalDate;
import java.util.UUID;

/** Saisine d'une tutelle ; sans date de réponse, elle est attendue. */
public record SaisineTutelleOutput(UUID id, Tutelle tutelle, String tutelleLibelle, LocalDate saisieLe,
                                   String referenceCourrier, LocalDate repondueLe, String referenceReponse) {
}
