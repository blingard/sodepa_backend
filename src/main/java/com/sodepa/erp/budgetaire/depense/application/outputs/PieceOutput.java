package com.sodepa.erp.budgetaire.depense.application.outputs;

import java.time.Instant;
import java.util.UUID;

/** Pièce jointe à une dépense, archivée dans la GED. */
public record PieceOutput(UUID id, String type, String libelle, String nomFichier, String deposePar,
                          Instant deposeLe) {
}
