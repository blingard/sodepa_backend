package com.sodepa.erp.budgetaire.plan.application.controle;

import java.util.List;

/**
 * Rapport d'analyse d'un fichier de plan de codification.
 *
 * @param erreurs        erreurs bloquantes ; tant qu'il en reste une, rien n'est chargé
 * @param avertissements points à vérifier, qui n'empêchent pas l'import
 * @param ecarts         écarts contre l'arbre en vigueur ; vides si le fichier est en erreur
 * @param inchanges      éléments du fichier identiques à l'arbre
 * @param plan           éléments lus du fichier, contrôlés ; l'instantané de la version
 */
public record RapportPlan(List<ErreurPlan> erreurs, List<ErreurPlan> avertissements, List<EcartPlan> ecarts,
                          int inchanges, List<ElementPlan> plan) {

    public RapportPlan {
        erreurs = List.copyOf(erreurs);
        avertissements = List.copyOf(avertissements);
        ecarts = List.copyOf(ecarts);
        plan = List.copyOf(plan);
    }

    /** Vrai si le fichier peut être soumis. */
    public boolean valide() {
        return erreurs.isEmpty();
    }

    /** Nombre d'écarts de ce type. */
    public int compte(TypeEcart type) {
        return (int) ecarts.stream().filter(e -> e.type() == type).count();
    }
}
