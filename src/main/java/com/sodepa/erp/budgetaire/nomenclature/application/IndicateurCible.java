package com.sodepa.erp.budgetaire.nomenclature.application;

import java.math.BigDecimal;

/**
 * Un indicateur d'un élément de la nomenclature et sa cible (F-BUD-002) :
 * « part du cheptel vacciné », 95, « % ».
 *
 * <p>
 * L'unité est un texte court plutôt qu'une liste fermée : la procédure ne fixe
 * pas les indicateurs, et ceux du budget-programme se comptent aussi bien en
 * pourcentage qu'en têtes, en doses ou en kilomètres. Les rapports de
 * performance (lot B4) les croiseront avec l'exécution.
 * </p>
 *
 * @param libelle ce que l'on mesure
 * @param unite   unité de la cible (« % », « têtes », « doses »…)
 * @param cible   valeur visée pour l'exercice, positive ou nulle
 */
public record IndicateurCible(String libelle, String unite, BigDecimal cible) {
}
