package com.sodepa.erp.budgetaire.plan.application.lecture;

/**
 * Lit un fichier de plan de codification et en rend les lignes, en texte brut.
 *
 * <p>
 * Le lecteur ne connaît aucune règle du domaine : il repère les onglets et les
 * colonnes, et rend chaque cellule telle qu'écrite, avec son numéro de ligne.
 * Les contrôles ({@code ControlesPlan}) font le reste. Si la SODEPA impose son
 * propre format de fichier, seul le lecteur change (propositions Q-01/Q-03, P7).
 * </p>
 */
public interface LecteurPlan {

    /**
     * @param contenu octets du fichier déposé
     * @return les lignes lues ; un fichier illisible, ou sans l'onglet ou la
     *         colonne attendus, rend des erreurs de structure et aucune ligne
     */
    ContenuPlanBrut lire(byte[] contenu);
}
