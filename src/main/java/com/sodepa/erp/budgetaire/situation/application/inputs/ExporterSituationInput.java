package com.sodepa.erp.budgetaire.situation.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/** Export de la situation demandée : mêmes filtres et même périmètre que l'écran. */
public record ExporterSituationInput(SituationInput situation, FormatExport format) {
}
