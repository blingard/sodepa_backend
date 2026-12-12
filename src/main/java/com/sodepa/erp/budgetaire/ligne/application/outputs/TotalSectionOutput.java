package com.sodepa.erp.budgetaire.ligne.application.outputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;

/**
 * Total des lignes d'une section dans un sens : ce que l'écran affiche
 * au-dessus du tableau, dépenses et recettes séparées, sans relire toutes
 * les pages.
 *
 * <p>
 * Le sens est porté à part parce que la section ne suffit pas à séparer
 * dépenses et recettes : l'investissement a les deux (une acquisition
 * d'immobilisation, une subvention d'équipement). Additionner par section
 * rangerait une recette d'investissement parmi les dépenses.
 * </p>
 *
 * @param section       fonctionnement, investissement ou produits
 * @param sens          dépense ou recette
 * @param nombre        nombre de lignes
 * @param creditInitial crédit initial cumulé, en FCFA
 */
public record TotalSectionOutput(SectionBudgetaire section, SensBudgetaire sens, long nombre, long creditInitial) {
}
