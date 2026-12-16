package com.sodepa.erp.ged.core.spi;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Port SPI d'intégration avec un moteur de workflow de validation / approbation.
 */
public interface GedWorkflowPort {

    GedWorkflowInstanceRef startWorkflow(GedWorkflowStartCommand command);

    Optional<GedWorkflowStatus> findWorkflowStatus(UUID workflowInstanceId);

    record GedWorkflowStartCommand(
            UUID documentId,
            String documentChrono,
            UUID workflowDefinitionId,
            String workflowDefinitionCode,
            String initiatorUserId,
            String unitCode,
            Map<String, Object> contextVariables
    ) {
    }

    record GedWorkflowInstanceRef(
            UUID workflowInstanceId,
            String status
    ) {
    }

    record GedWorkflowStatus(
            UUID workflowInstanceId,
            String status,
            String currentStepCode,
            Integer currentStepOrder
    ) {
    }
}
