package com.sodepa.erp.budgetaire.plan.application.outputs;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.util.List;

/**
 * Élément d'une version du plan, avec ses descendants : l'instantané relu tel
 * qu'il a été signé, même si l'arbre en vigueur a changé depuis.
 *
 * @param code        code du plan de codification
 * @param libelle     libellé signé
 * @param description description, éventuellement vide
 * @param niveau      programme, action, activité ou tâche
 * @param responsable identifiant de connexion du responsable au jour de l'import
 * @param indicateurs indicateurs et cibles
 * @param enfants     éléments du niveau juste en dessous
 */
public record NoeudPlanOutput(String code, String libelle, String description, NiveauProgrammatique niveau,
                              String responsable, List<IndicateurCible> indicateurs, List<NoeudPlanOutput> enfants) {
}
