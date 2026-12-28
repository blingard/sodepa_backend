package com.sodepa.erp.budgetaire.campagne.application.inputs;

import java.util.UUID;

/** Désigne une pièce d'une campagne. */
public record PieceCampagneInput(Integer annee, UUID pieceId) {
}
