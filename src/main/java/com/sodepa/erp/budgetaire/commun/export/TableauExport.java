package com.sodepa.erp.budgetaire.commun.export;

import java.util.List;

/**
 * Contenu d'un export : un titre, quelques lignes de contexte (objet, date
 * d'édition, auteur), puis un tableau.
 *
 * <p>
 * Le même contenu produit le classeur et le PDF : les deux fichiers disent
 * exactement la même chose, ce qu'un auditeur attend.
 * </p>
 *
 * @param titre    titre du document et nom de la feuille
 * @param contexte lignes affichées sous le titre
 * @param colonnes colonnes du tableau
 * @param lignes   une liste de valeurs par ligne, dans l'ordre des colonnes ; {@code null} = cellule vide
 */
public record TableauExport(String titre, List<String> contexte, List<ColonneExport> colonnes,
                            List<List<Object>> lignes) {
}
