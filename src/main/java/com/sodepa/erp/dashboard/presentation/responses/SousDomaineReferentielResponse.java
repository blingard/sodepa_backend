package com.sodepa.erp.dashboard.presentation.responses;

/**
 * Sous-domaine du référentiel (REF-01 à REF-07), proposé à la création d'une
 * famille : le code est la valeur de {@code sousDomaine}, le libellé celui que
 * rend {@code sousDomaineLibelle}.
 *
 * @param code    code du sous-domaine (ex. {@code REF-03})
 * @param libelle libellé affiché
 */
public record SousDomaineReferentielResponse(String code, String libelle) {
}
