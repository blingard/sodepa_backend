package com.sodepa.erp.budgetaire.projet.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/** Export d'une comparaison. */
public record ExporterComparaisonInput(Integer annee, String de, String a, FormatExport format) {
}
