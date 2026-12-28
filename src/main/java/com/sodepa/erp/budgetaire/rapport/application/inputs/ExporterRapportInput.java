package com.sodepa.erp.budgetaire.rapport.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

import java.util.UUID;

public record ExporterRapportInput(UUID rapportId, FormatExport format) {
}
