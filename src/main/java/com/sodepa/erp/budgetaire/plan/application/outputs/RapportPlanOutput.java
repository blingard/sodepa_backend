package com.sodepa.erp.budgetaire.plan.application.outputs;

import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.RapportPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;

import java.util.List;

/**
 * Rapport d'analyse d'un fichier de plan, tel que l'écran l'affiche.
 *
 * @param valide         vrai si le fichier peut être soumis
 * @param totaux         nombre d'écarts par type ; zéros pour un fichier en erreur
 * @param erreurs        erreurs bloquantes, ligne par ligne
 * @param avertissements points à vérifier, non bloquants
 * @param ecarts         écarts contre le plan en vigueur, par type puis par code
 */
public record RapportPlanOutput(boolean valide, TotauxPlanOutput totaux, List<ErreurPlan> erreurs,
                                List<ErreurPlan> avertissements, List<EcartPlan> ecarts) {

    /**
     * @param ecarts ceux du rapport, responsables nommés : le rapport les désigne par leur identifiant de connexion
     */
    public static RapportPlanOutput depuis(RapportPlan rapport, List<EcartPlan> ecarts) {
        return new RapportPlanOutput(rapport.valide(),
                new TotauxPlanOutput(rapport.compte(TypeEcart.CREATION), rapport.compte(TypeEcart.MODIFICATION),
                        rapport.compte(TypeEcart.REACTIVATION), rapport.compte(TypeEcart.RETRAIT), rapport.inchanges()),
                rapport.erreurs(), rapport.avertissements(), ecarts);
    }
}
