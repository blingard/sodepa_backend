package com.sodepa.erp.workflow.infrastructure.entities;

import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Qui peut lancer un circuit : un poste, un compte ou une unité, un seul par
 * ligne. Un circuit sans aucune ligne se lance par qui en a déjà le droit.
 */
@Entity
@Table(name = "workflows_lanceurs", indexes = {
        @Index(name = "idx_workflows_lanceurs_circuit", columnList = "workflow_definition_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowLanceurEntity {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workflow_definition_id", nullable = false)
    private WorkflowDefinitionEntity workflowDefinition;

    /** Quiconque occupe ce poste. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "poste_id")
    private PosteEntity poste;

    /** Ce compte, quel que soit son poste. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "utilisateur_id")
    private UtilisateurEntity utilisateur;

    /** Quiconque occupe un poste de cette unité, sans ses sous-unités. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unite_organisationnelle_id")
    private UniteOrganisationnelleEntity uniteOrganisationnelle;

    /** La même désignation, sur un autre circuit ou une autre version. */
    public WorkflowLanceurEntity copiePour(WorkflowDefinitionEntity circuit) {
        return new WorkflowLanceurEntity(UUID.randomUUID(), circuit, poste, utilisateur, uniteOrganisationnelle);
    }
}
