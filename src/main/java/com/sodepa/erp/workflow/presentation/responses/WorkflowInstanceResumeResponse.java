package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Une ligne de la supervision des instances : de quoi situer un dossier sans
 * charger ses tâches.
 *
 * @param etapeCourantePosition rang de l'étape courante parmi les étapes actives (1 = première) ; 0 si inconnu
 * @param nombreEtapes          étapes actives du circuit suivi
 * @param enAttenteDe           personnes ou postes dont une décision est attendue
 * @param enRetard              une tâche en attente a dépassé son échéance
 */
public record WorkflowInstanceResumeResponse(
        UUID id,
        UUID definitionId,
        String definitionCode,
        String definitionIntitule,
        Integer definitionVersion,
        WorkflowDomaine domaine,
        String entityName,
        String entityId,
        boolean essai,
        String initiateurNom,
        String uniteOrganisationnelleNom,
        StatutWorkflowInstance statut,
        String etapeCouranteIntitule,
        int etapeCourantePosition,
        int nombreEtapes,
        List<String> enAttenteDe,
        boolean enRetard,
        Instant dateInitiation,
        Instant dateCloture) {
}
