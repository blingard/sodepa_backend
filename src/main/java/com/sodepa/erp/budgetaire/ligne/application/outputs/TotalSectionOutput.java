package com.sodepa.erp.budgetaire.ligne.application.outputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;

/**
 * Total des lignes d'une section : ce que l'écran affiche au-dessus du
 * tableau, charges et produits séparés, sans relire toutes les pages.
 *
 * @param section       fonctionnement, investissement ou produits
 * @param nombre        nombre de lignes
 * @param creditInitial crédit initial cumulé, en FCFA
 */
public record TotalSectionOutput(SectionBudgetaire section, long nombre, long creditInitial) {
}
