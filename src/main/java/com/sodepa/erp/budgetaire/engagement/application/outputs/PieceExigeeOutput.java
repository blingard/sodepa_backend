package com.sodepa.erp.budgetaire.engagement.application.outputs;

import com.sodepa.erp.budgetaire.engagement.application.TypePiece;

/**
 * Pièce exigée par la procédure.
 *
 * @param jointes nombre de pièces de ce type au dossier
 */
public record PieceExigeeOutput(TypePiece type, String libelle, int nombre, int jointes) {

    public boolean manque() {
        return jointes < nombre;
    }
}
