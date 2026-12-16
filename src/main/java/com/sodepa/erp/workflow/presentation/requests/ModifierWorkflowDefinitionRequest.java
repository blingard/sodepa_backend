package com.sodepa.erp.workflow.presentation.requests;

import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;
import java.util.UUID;

/**
 * Requête pour modifier une définition de circuit de workflow existante.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ModifierWorkflowDefinitionRequest {

    /**
     * Intitulé officiel ou désignation dans le cadre des opérations SODEPA.
     */
    @NotBlank
    private String intitule;

    /**
     * Description détaillée et informations contextuelles dans le cadre des opérations SODEPA.
     */
    private String description;

    /**
     * Champ domaine : domaine utilisé pour le pilotage et le suivi dans ModifierWorkflowDefinitionRequest.
     */
    private WorkflowDomaine domaine;

    /** Ce sur quoi porte le circuit ; absent : inchangé. Ne change plus après la première mise en service. */
    private String entite;

    /** Opération sous circuit que valide ce circuit ; absent : inchangée, vide : retirée. */
    private String operation;

    /**
     * Identifiant unique technique (UUID) de l'élément metier associé.
     */
    private UUID metierId;
    /**
     * Identifiant unique technique (UUID) de l'élément uniteorganisationnelle associé.
     */
    private UUID uniteOrganisationnelleId;

    /**
     * Permission exigée pour initier le circuit ; absente, tout compte actif peut l'initier.
     */
    private Permissions permissionInitiatrice;

    /**
     * Qui peut lancer le circuit, s'il porte sur un type d'entité : eux seuls reçoivent le droit
     * de créer. Absent : inchangé ; vide : quiconque a déjà ce droit.
     */
    private List<LanceurRequest> lanceurs;

    /**
     * Indicateur d'activation opérationnelle (true si actif, false si archivé/désactivé) dans le cadre des opérations SODEPA.
     */
    private Boolean actif;

    private List<CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest> etapes;
}
