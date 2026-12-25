package com.sodepa.erp.budgetaire.nomenclature.application.inputs;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;

import java.util.List;
import java.util.UUID;

/**
 * Demande de création d'un élément de la nomenclature, telle que reçue.
 *
 * <p>Le code n'est jamais saisi : il est attribué à la création réelle,
 * d'après le rang de l'élément sous son parent ({@code 2027-01} pour un
 * programme, {@code 2027-0101} pour sa première action…).</p>
 *
 * @param niveau        programme, action, activité ou tâche
 * @param libelle       libellé
 * @param description   description facultative
 * @param parentId      élément du niveau juste au-dessus ; absent pour un programme
 * @param responsableId utilisateur responsable ; obligatoire pour un programme
 * @param indicateurs   indicateurs et cibles, éventuellement aucun
 * @param motifDoublon  motif qui maintient la création malgré un élément de même libellé sous le même parent
 */
public record CreerElementInput(
        NiveauProgrammatique niveau,
        String libelle,
        String description,
        UUID parentId,
        UUID responsableId,
        List<IndicateurCible> indicateurs,
        String motifDoublon
) {

    /** Élément sans indicateur ni motif. */
    public CreerElementInput(NiveauProgrammatique niveau, String libelle, String description,
                             UUID parentId, UUID responsableId) {
        this(niveau, libelle, description, parentId, responsableId, List.of(), null);
    }
}
