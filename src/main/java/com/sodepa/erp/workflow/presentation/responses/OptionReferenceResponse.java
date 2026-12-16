package com.sodepa.erp.workflow.presentation.responses;

/**
 * Entité proposée dans une liste avec recherche.
 *
 * @param valeur ce que le champ retient (identifiant ou code)
 */
public record OptionReferenceResponse(String valeur, String code, String libelle) {
}
