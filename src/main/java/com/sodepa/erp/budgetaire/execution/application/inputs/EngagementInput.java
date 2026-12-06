package com.sodepa.erp.budgetaire.execution.application.inputs;

import java.time.LocalDate;
import java.util.List;

/**
 * Engagement d'un bon d'engagement signé, sur une ou plusieurs lignes
 * (RG-BUD-029).
 *
 * @param cleVisa clé de la mise de côté que le BE consomme : tout son reliquat est
 *                libéré, sur toutes ses lignes (RG-BUD-023). Nulle pour un
 *                engagement sans visa préalable (paie, engagement direct du SB).
 */
public record EngagementInput(String cle, PieceOrigine piece, LocalDate dateOperation, String cleVisa,
                              List<Imputation> imputations) {
}
