package com.sodepa.erp.budgetaire.ligne.application.inputs;

import java.util.UUID;

/**
 * Demande de modification d'une ligne d'un exercice en préparation. Elle porte
 * l'état voulu : la source et le crédit en vigueur sont à renvoyer s'ils ne
 * changent pas.
 *
 * @param id            ligne
 * @param sourceId      source de financement ; absente, elle est retirée (recette seulement)
 * @param creditInitial crédit en FCFA
 */
public record ModifierLigneInput(UUID id, UUID sourceId, Long creditInitial) {
}
