package com.sodepa.erp.budgetaire.anomalie.application.inputs;

import java.util.UUID;

public record TraiterAnomalieInput(UUID anomalieId, String commentaire) {
}
