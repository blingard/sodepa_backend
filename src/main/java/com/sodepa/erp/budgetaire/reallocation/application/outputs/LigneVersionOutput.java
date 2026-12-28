package com.sodepa.erp.budgetaire.reallocation.application.outputs;

import java.util.UUID;

/** Crédit d'une ligne dans une version du budget. */
public record LigneVersionOutput(UUID ligneId, String reference, String libelle, String structure, long creditInitial,
                                 long credit, long ecart) {
}
