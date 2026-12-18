package com.sodepa.erp.dashboard.application;

import java.util.List;
import java.util.Map;

/**
 * Import en masse de fiches d'une famille (F-REF-007) : le formulaire de
 * l'opération sous circuit {@code MDM_IMPORT}.
 *
 * @param codeFamille    famille cible
 * @param lignes         lignes à importer, clé → valeur ({@code codeFiche}, {@code libelle}, {@code codeUnitePerimetre}…)
 * @param auteurUsername opérateur de l'import
 * @param motifDoublon   motif qui fait accepter les lignes ressemblant à une fiche existante ;
 *                       sans lui, ces lignes sont rejetées au rapport
 */
public record ImportFichesMdm(String codeFamille, List<Map<String, String>> lignes, String auteurUsername,
                             String motifDoublon) {
}
