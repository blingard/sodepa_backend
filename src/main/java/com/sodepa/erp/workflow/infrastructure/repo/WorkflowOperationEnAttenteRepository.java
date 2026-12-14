package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface WorkflowOperationEnAttenteRepository extends JpaRepository<WorkflowOperationEnAttenteEntity, UUID> {

    /** Opérations d'une instance, dans l'ordre où elles s'exécutent. */
    List<WorkflowOperationEnAttenteEntity> findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(UUID instanceId);
}
