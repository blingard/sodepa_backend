package com.sodepa.erp.budgetaire.situation.application.inputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.situation.application.AxeSituation;

import java.util.UUID;

/**
 * Situation demandée. Un filtre absent ne restreint rien ; le périmètre de
 * l'utilisateur s'applique toujours.
 *
 * @param axe       regroupement, par programme à défaut
 * @param elementId élément de la nomenclature, avec toute sa branche
 */
public record SituationInput(UUID exerciceId, AxeSituation axe, UUID structureId, UUID elementId, UUID natureId,
                             UUID sourceId, SectionBudgetaire section) {
}
