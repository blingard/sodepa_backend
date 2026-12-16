package com.sodepa.erp.ged.adapters.sodepa;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedWorkflowPort;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowInstanceRepository;
import com.sodepa.erp.workflow.presentation.requests.DemarrerWorkflowRequest;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Adaptateur SODEPA raccordant le noyau hexagonal GED au Moteur de Workflow Universel
 * sous l'entité directe {@code DOCUMENT_GED}.
 */
@Service
@RequiredArgsConstructor
public class SodepaGedWorkflowAdapter implements GedWorkflowPort {

    public static final String ENTITY_NAME = "DOCUMENT_GED";
    private static final String DEFAULT_WORKFLOW_CODE = "WF-DOCUMENT_GED";

    private final WorkflowService workflowService;
    private final WorkflowDefinitionRepository definitionRepository;
    private final WorkflowInstanceRepository instanceRepository;

    @Override
    public GedWorkflowInstanceRef startWorkflow(GedWorkflowStartCommand command) {
        if (command == null || command.documentId() == null) {
            throw new GedValidationException("Document cible manquant pour le démarrage du workflow.");
        }
        UUID initiatorId;
        try {
            initiatorId = UUID.fromString(command.initiatorUserId());
        } catch (Exception ex) {
            throw new GedValidationException("Identifiant utilisateur initiateur invalide pour le workflow.", ex);
        }

        WorkflowDefinitionEntity definition = resolveDefinition(command);
        DemarrerWorkflowRequest request = DemarrerWorkflowRequest.builder()
                .workflowDefinitionId(definition.getId())
                .workflowDefinitionCode(definition.getCode())
                .entityName(ENTITY_NAME)
                .entityId(command.documentId().toString())
                .initiateurId(initiatorId)
                .contexte(command.contextVariables())
                .build();

        WorkflowInstanceResponse started = workflowService.demarrerWorkflow(request);
        String status = started.getStatut() != null ? started.getStatut().name() : "EN_COURS";
        return new GedWorkflowInstanceRef(started.getId(), status);
    }

    @Override
    public Optional<GedWorkflowStatus> findWorkflowStatus(UUID workflowInstanceId) {
        if (workflowInstanceId == null) {
            return Optional.empty();
        }
        return instanceRepository.findById(workflowInstanceId)
                .map(this::toStatus);
    }

    private WorkflowDefinitionEntity resolveDefinition(GedWorkflowStartCommand command) {
        Optional<WorkflowDefinitionEntity> found = Optional.empty();
        if (command.workflowDefinitionId() != null) {
            found = definitionRepository.findById(command.workflowDefinitionId());
        } else if (command.workflowDefinitionCode() != null && !command.workflowDefinitionCode().isBlank()) {
            found = definitionRepository.findByCode(command.workflowDefinitionCode().trim());
        } else {
            found = definitionRepository.findFirstByMetierCodeAndActifTrue(ENTITY_NAME)
                    .or(() -> definitionRepository.findByCode(DEFAULT_WORKFLOW_CODE));
        }

        WorkflowDefinitionEntity def = found.orElseThrow(() -> new GedValidationException(
                "Circuit de validation introuvable pour le document GED."));
        if (!def.isActif()) {
            throw new GedValidationException("Le circuit de validation [" + def.getCode() + "] est désactivé.");
        }
        return def;
    }

    private GedWorkflowStatus toStatus(WorkflowInstanceEntity inst) {
        String stepCode = inst.getEtapeCourante() != null ? inst.getEtapeCourante().getCodeEtape() : null;
        Integer stepOrder = inst.getEtapeCourante() != null ? inst.getEtapeCourante().getOrdre() : null;
        return new GedWorkflowStatus(
                inst.getId(),
                inst.getStatut() != null ? inst.getStatut().name() : "INCONNU",
                stepCode,
                stepOrder
        );
    }
}
