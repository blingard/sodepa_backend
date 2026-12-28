package com.sodepa.erp.budgetaire.situation.application.outputs;

import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.util.List;
import java.util.UUID;

/**
 * Un regroupement de la situation.
 *
 * @param id       objet du regroupement (élément, structure, nature, source ou ligne) ; {@code null} pour
 *                 les recettes sans source de financement
 * @param niveau   niveau de l'élément, sur les axes de la nomenclature seulement
 * @param detail   complément d'une rangée par ligne : la structure ; {@code null} ailleurs
 * @param enfants  subdivisions, sur l'axe PROGRAMME seulement
 */
public record GroupeSituationOutput(UUID id, String code, String libelle, NiveauProgrammatique niveau, String detail,
                                    MontantsSituation depenses, MontantsSituation recettes,
                                    List<GroupeSituationOutput> enfants) {
}
