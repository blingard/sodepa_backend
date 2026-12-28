package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/** Export d'un état du projet de budget. */
public record ExporterProjetInput(Integer annee, int numero, FormatExport format) {
}
