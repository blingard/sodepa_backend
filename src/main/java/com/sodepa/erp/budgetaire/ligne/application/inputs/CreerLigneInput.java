package com.sodepa.erp.budgetaire.ligne.application.inputs;

import java.util.UUID;

/**
 * Demande de création d'une ligne budgétaire.
 *
 * @param exerciceId    exercice en préparation
 * @param structureId   structure budgétaire active
 * @param elementId     élément actif de la nomenclature, sans enfant actif
 * @param natureId      nature active
 * @param sourceId      source de financement ; obligatoire pour une nature de dépense
 * @param creditInitial crédit en FCFA, entier positif ou nul
 */
public record CreerLigneInput(UUID exerciceId, UUID structureId, UUID elementId, UUID natureId, UUID sourceId,
                              Long creditInitial) {
}
