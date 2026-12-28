package com.sodepa.erp.budgetaire.reallocation.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

import java.util.UUID;

/** Export du tableau rectifié d'une réallocation exécutée. */
public record ExporterTableauInput(UUID reallocationId, FormatExport format) {
}
