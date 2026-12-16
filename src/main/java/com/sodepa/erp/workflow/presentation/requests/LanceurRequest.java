package com.sodepa.erp.workflow.presentation.requests;

import java.util.UUID;

/**
 * Qui peut lancer un circuit : un poste, un compte ou une unité, un seul
 * renseigné.
 */
public record LanceurRequest(UUID posteId, UUID utilisateurId, UUID uniteOrganisationnelleId) {
}
