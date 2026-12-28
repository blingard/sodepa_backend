package com.sodepa.erp.budgetaire.anomalie.application.outputs;

import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.TypeAnomalie;

import java.time.Instant;
import java.util.UUID;

/** Échange à régulariser. */
public record AnomalieOutput(UUID id, TypeAnomalie type, String typeLibelle, String reference, String message,
                             EtatAnomalie etat, Instant signaleeLe, int occurrences, String traiteeParNom,
                             Instant traiteeLe, String commentaire) {
}
