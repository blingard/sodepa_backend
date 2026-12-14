package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;

import java.util.Map;

/**
 * Compteurs de la boîte de réception de la personne connectée, sur le même
 * périmètre que la liste paginée {@code GET /workflows/taches/my-tasks}.
 *
 * @param total      nombre de tâches
 * @param enRetard   tâches dont l'échéance est passée
 * @param parDomaine nombre de tâches par domaine de circuit (domaines présents seulement)
 */
public record SyntheseBoiteReceptionResponse(long total, long enRetard, Map<WorkflowDomaine, Long> parDomaine) {
}
