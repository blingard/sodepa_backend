package com.sodepa.erp.budgetaire.etat.application.inputs;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;

/**
 * Export d'une liste : les filtres de l'écran, et le format du fichier.
 *
 * @param filtres filtres de la liste ; sa pagination est ignorée, l'export porte sur toutes les lignes
 * @param <F>     filtres de la liste exportée
 */
public record ExporterListeInput<F>(F filtres, FormatExport format) {
}
