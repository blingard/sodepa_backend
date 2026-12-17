package com.sodepa.erp.budgetaire.source.application.inputs;

import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;

/**
 * Demande de création d'une source de financement. Le code
 * ({@code SF-AAAA-NNNN}) est attribué à la création réelle, jamais saisi.
 *
 * @param libelle      libellé (« Ressources propres »)
 * @param type         ressources propres, subvention ou partenaire
 * @param bailleur     partenaire ou bailleur ; obligatoire pour un partenaire
 * @param motifDoublon motif qui maintient la création malgré une source de même libellé
 */
public record CreerSourceInput(String libelle, TypeSourceFinancement type, String bailleur, String motifDoublon) {
}
