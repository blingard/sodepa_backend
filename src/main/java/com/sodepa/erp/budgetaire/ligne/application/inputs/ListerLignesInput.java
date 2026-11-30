package com.sodepa.erp.budgetaire.ligne.application.inputs;

import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Lignes d'un exercice, triées par élément, structure puis nature.
 *
 * @param pageable    page demandée, plafonnée à 100 lignes
 * @param exerciceId  exercice, obligatoire
 * @param structureId filtre facultatif
 * @param elementId   filtre facultatif
 * @param natureId    filtre facultatif
 * @param sourceId    filtre facultatif
 * @param section     filtre facultatif : fonctionnement, investissement ou produits
 */
public record ListerLignesInput(Pageable pageable, UUID exerciceId, UUID structureId, UUID elementId, UUID natureId,
                                UUID sourceId, SectionBudgetaire section) {
}
