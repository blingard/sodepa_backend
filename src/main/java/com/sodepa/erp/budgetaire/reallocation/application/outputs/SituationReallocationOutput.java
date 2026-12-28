package com.sodepa.erp.budgetaire.reallocation.application.outputs;

/** Montants d'une ligne, lus au moment où le dossier s'ouvre. */
public record SituationReallocationOutput(long creditInitial, long creditOuvert, long misDeCote, long engage,
                                          long disponible) {
}
