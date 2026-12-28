package com.sodepa.erp.budgetaire.plan.application.lecture;

import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;

import java.util.List;

/**
 * Ce que le lecteur a tiré du fichier.
 *
 * @param plan        lignes non vides de l'onglet « Plan », dans l'ordre du fichier
 * @param indicateurs lignes non vides de l'onglet « Indicateurs »
 * @param erreurs     erreurs de structure (fichier illisible, onglet ou colonne
 *                    absents) ; quand il y en a, aucune ligne n'est rendue
 */
public record ContenuPlanBrut(List<LignePlanBrute> plan, List<LigneIndicateurBrute> indicateurs,
                              List<ErreurPlan> erreurs) {

    public ContenuPlanBrut {
        plan = List.copyOf(plan);
        indicateurs = List.copyOf(indicateurs);
        erreurs = List.copyOf(erreurs);
    }

    /** Fichier inexploitable : seules les erreurs de structure sont rendues. */
    public static ContenuPlanBrut illisible(List<ErreurPlan> erreurs) {
        return new ContenuPlanBrut(List.of(), List.of(), erreurs);
    }
}
