package com.sodepa.erp.workflow.presentation.responses;

import java.util.List;

/**
 * Entité que le valideur d'une étape saisit en approuvant ; elle sera créée à
 * la fin du circuit.
 *
 * @param champs champs du formulaire ; {@code valeurActuelle} reprend une saisie
 *               déjà faite, ou la valeur imposée d'un champ verrouillé
 */
public record FormulaireCreationResponse(String type, String libelle, List<ChampModifiableResponse> champs) {
}
