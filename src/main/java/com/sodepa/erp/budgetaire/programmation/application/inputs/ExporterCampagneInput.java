package com.sodepa.erp.budgetaire.programmation.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/** Export d'un état de la campagne. */
public record ExporterCampagneInput(Integer annee, FormatExport format) {
}
