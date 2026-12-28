package com.sodepa.erp.budgetaire.plan.application.outputs;

import java.util.List;

/**
 * Une version du plan de codification et son contenu.
 *
 * @param version en-tête, pièces et totaux
 * @param arbre   programmes de la version, avec leurs descendants
 */
public record VersionPlanDetailOutput(VersionPlanOutput version, List<NoeudPlanOutput> arbre) {
}
