package com.sodepa.erp.budgetaire.cloture.application.inputs;

import java.util.UUID;

/** @param ligneCibleId ligne de l'exercice suivant qui reprend {@code ligneSourceId} */
public record DesignerLigneInput(Integer annee, UUID reportId, UUID ligneSourceId, UUID ligneCibleId) {
}
