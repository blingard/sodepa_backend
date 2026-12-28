package com.sodepa.erp.budgetaire.plan.application.lecture;

/**
 * Ligne de l'onglet « Plan », cellules en texte, sans espaces autour ; une
 * cellule vide vaut {@code null}.
 *
 * @param ligne       numéro de la ligne dans le classeur, à partir de 1 (en-tête compris)
 * @param niveau      programme, action, activité ou tâche, tel qu'écrit
 * @param code        code de l'élément
 * @param codeParent  code de l'élément parent
 * @param libelle     libellé
 * @param description description
 * @param responsable identifiant de connexion du responsable
 */
public record LignePlanBrute(
        int ligne,
        String niveau,
        String code,
        String codeParent,
        String libelle,
        String description,
        String responsable
) {
}
