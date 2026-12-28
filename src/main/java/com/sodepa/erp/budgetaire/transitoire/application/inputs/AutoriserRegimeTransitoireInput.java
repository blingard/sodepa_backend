package com.sodepa.erp.budgetaire.transitoire.application.inputs;

import java.util.Set;
import java.util.UUID;

/** Autorisation, ou remplacement de la liste des natures autorisées, pour un exercice. */
public record AutoriserRegimeTransitoireInput(int annee, String referenceActe, String motif, Set<UUID> natures) {
}
