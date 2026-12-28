package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;
import java.util.List;

/**
 * Paiement constaté par la Trésorerie sur un engagement liquidé (US-BUD-216).
 *
 * @param cleEngagement clé de l'engagement payé
 * @param imputations   montant payé sur chaque ligne, au plus ce qui y est liquidé et impayé
 */
public record PaiementInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleEngagement,
                            List<Imputation> imputations) {
}
