package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;
import java.util.List;

/**
 * Liquidation de tout ou partie d'un engagement, sur facture et service fait
 * (RG-BUD-025).
 *
 * @param cleEngagement clé de l'engagement liquidé
 * @param imputations   montant dû sur chaque ligne ; vide pour une liquidation définitive qui
 *                      ne fait que rendre le reliquat
 * @param definitive    dernière liquidation : le reliquat de l'engagement redevient disponible
 */
public record LiquidationInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleEngagement,
                               List<Imputation> imputations, boolean definitive) {
}
