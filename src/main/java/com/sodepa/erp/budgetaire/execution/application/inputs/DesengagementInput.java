package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;
import java.util.List;

/**
 * Désengagement de tout ou partie d'un engagement : BE annulé, bon de commande
 * non exécuté (RG-BUD-036).
 *
 * @param cleEngagement clé de l'engagement réduit
 * @param imputations   montant rendu sur chaque ligne, au plus ce qui y reste engagé
 */
public record DesengagementInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleEngagement,
                                 List<Imputation> imputations) {
}
