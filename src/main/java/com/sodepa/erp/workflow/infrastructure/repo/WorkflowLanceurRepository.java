package com.sodepa.erp.workflow.infrastructure.repo;

import com.sodepa.erp.workflow.infrastructure.entities.WorkflowLanceurEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** Désignations des lanceurs de circuits, lues à chaque calcul de droits : des colonnes, pas d'entités. */
public interface WorkflowLanceurRepository extends JpaRepository<WorkflowLanceurEntity, UUID> {

    /** Un circuit en service. */
    record CircuitEnService(UUID id, String entite, String intitule, UUID uniteId) {
    }

    /** Une désignation d'un circuit en service : une seule des trois cibles est renseignée. */
    record Designation(UUID circuitId, UUID posteId, UUID compteId, UUID uniteId) {
    }

    @Query("""
            SELECT new com.sodepa.erp.workflow.infrastructure.repo.WorkflowLanceurRepository$Designation(
                d.id, l.poste.id, l.utilisateur.id, l.uniteOrganisationnelle.id)
            FROM WorkflowLanceurEntity l JOIN l.workflowDefinition d
            WHERE d.actif = true AND d.code NOT LIKE '%#%'
            """)
    List<Designation> designationsEnService();

    @Query("""
            SELECT new com.sodepa.erp.workflow.infrastructure.repo.WorkflowLanceurRepository$CircuitEnService(
                d.id, d.entite, d.intitule, d.uniteOrganisationnelle.id)
            FROM WorkflowDefinitionEntity d
            WHERE d.actif = true AND d.code NOT LIKE '%#%'
            """)
    List<CircuitEnService> circuitsEnService();
}
