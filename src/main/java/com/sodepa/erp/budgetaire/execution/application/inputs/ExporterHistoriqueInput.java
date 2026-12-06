package com.sodepa.erp.budgetaire.execution.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

import java.util.UUID;

/** Export de tout l'historique d'une ligne (US-BUD-114). */
public record ExporterHistoriqueInput(UUID ligneId, FormatExport format) {
}
