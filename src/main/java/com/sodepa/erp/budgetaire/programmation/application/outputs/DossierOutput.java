package com.sodepa.erp.budgetaire.programmation.application.outputs;

import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;

import java.time.Instant;

/** Avancement d'un dossier dans son circuit. */
public record DossierOutput(EtatDossier etat, String motifRenvoi, String soumisPar, Instant soumisLe, String validePar,
                            Instant valideLe) {
}
