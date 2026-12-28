package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/** Export de l'état consolidé d'une année. */
public record ExporterEtatInput(int annee, FormatExport format) {
}
