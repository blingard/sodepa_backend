package com.sodepa.erp.budgetaire.engagement.application.outputs;

import java.time.Instant;
import java.util.UUID;

/** Point de contrôle d'un bon ; sans auteur tant qu'il n'est pas coché. */
public record ControleOutput(UUID id, String libelle, String controleParNom, Instant controleLe) {
}
