package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowOperationEnAttenteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface WorkflowOperationEnAttenteRepository extends JpaRepository<WorkflowOperationEnAttenteEntity, UUID> {

    /** Opérations d'une instance, dans l'ordre où elles s'exécutent. */
    List<WorkflowOperationEnAttenteEntity> findByWorkflowInstanceIdOrderByOrdreEtapeAscDateSaisieAsc(UUID instanceId);

    /**
     * Créations de ce type, saisies à une étape de circuit et pas encore
     * écrites, qui portent cette clé de doublon : [identifiant, circuit].
     *
     * @param exclue saisie à ne pas compter : celle qu'on contrôle, quand elle est corrigée
     */
    @Query(value = "SELECT CAST(id AS varchar), CAST(workflow_instance_id AS varchar) FROM workflows_operations_en_attente"
            + " WHERE type_entite = :type AND nature = 'CREATION' AND statut = 'EN_ATTENTE'"
            + " AND cle_doublon = :cle AND id <> :exclue", nativeQuery = true)
    List<Object[]> creationsEnAttenteAvecCle(@Param("type") String type, @Param("cle") String cle,
                                             @Param("exclue") UUID exclue);
}
