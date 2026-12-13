package com.sodepa.erp.budgetaire.plan.application.controle;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.util.List;

/**
 * Écart sur un élément, entre un plan de départ et un nouveau plan.
 *
 * @param type    création, réactivation, modification ou retrait
 * @param code    code de l'élément
 * @param niveau  niveau de l'élément
 * @param libelle libellé dans le nouveau plan ; dans le plan de départ pour un retrait
 * @param champs  champs changés ; vide pour une création ou un retrait
 */
public record EcartPlan(TypeEcart type, String code, NiveauProgrammatique niveau, String libelle,
                        List<ChampModifie> champs) {

    public EcartPlan {
        champs = champs == null ? List.of() : List.copyOf(champs);
    }
}
