package com.sodepa.erp.budgetaire.reallocation.application.outputs;

/**
 * Ce que la ligne source peut céder aujourd'hui (RG-BUD-014).
 *
 * @param source      nulle si la structure de la ligne est hors du périmètre de l'utilisateur
 * @param cible       idem
 * @param suffisant   le disponible couvre la demande ; nul si {@code source} l'est
 * @param transferable montant le plus élevé que la ligne source peut céder
 */
public record RecevabiliteOutput(SituationReallocationOutput source, SituationReallocationOutput cible,
                                 Boolean suffisant, Long transferable) {
}
