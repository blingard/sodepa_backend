package com.sodepa.erp.workflow.presentation.responses;

/**
 * Compteurs de l'écran des circuits, hors anciennes versions.
 *
 * @param total    circuits courants
 * @param actifs   circuits qui reçoivent les nouvelles demandes
 * @param inactifs brouillons et circuits mis à l'arrêt
 */
public record SyntheseCircuitsResponse(long total, long actifs, long inactifs) {
}
