package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;

import java.util.Map;

/**
 * Compteurs de la supervision des instances.
 *
 * @param total     toutes les instances du périmètre
 * @param enRetard  instances en cours dont une tâche en attente a dépassé son échéance
 * @param parStatut nombre d'instances par statut (tous les statuts, zéro compris)
 */
public record SyntheseInstancesResponse(long total, long enRetard, Map<StatutWorkflowInstance, Long> parStatut) {
}
