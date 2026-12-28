package com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter;

import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;

import java.util.List;

/** Pièces qui prouvent qu'une dépense est due, selon son type (RG-BUD-025). */
final class PiecesLiquidation {

    private PiecesLiquidation() {
    }

    static List<TypePiece> pour(TypeDepense type) {
        return switch (type) {
            case ACQUISITION, MARCHE, REPARATION_VEHICULE ->
                    List.of(TypePiece.FACTURE, TypePiece.SERVICE_FAIT, TypePiece.PV_RECEPTION);
            case ETUDE, FORMATION -> List.of(TypePiece.FACTURE, TypePiece.SERVICE_FAIT);
            case CONTRAT -> List.of(TypePiece.FACTURE);
            case MISSION -> List.of(TypePiece.JUSTIFICATIFS);
            // La décision signée, les TDR signés ou l'état de paie, déjà au dossier, fondent le paiement.
            case FOIRE, OBSEQUES, PAIE, CAISSE_B -> List.of();
        };
    }
}
