package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.ActionWorkflowAudit;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDecision;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO) représentant l'état d'exécution complet d'une instance de workflow.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowInstanceResponse {

    /** Identifiant unique de l'instance d'exécution. */
    private UUID id;

    /** Identifiant du modèle de définition de circuit parent. */
    private UUID definitionId;

    /** Code standardisé du circuit parent (ex: "WF-INFO-MEMO"). */
    private String definitionCode;

    /** Intitulé lisible du circuit parent. */
    private String definitionIntitule;

    /** Unité organisationnelle émettrice. */
    private UUID uniteOrganisationnelleId;

    /** Nom de l'unité organisationnelle émettrice. */
    private String uniteOrganisationnelleNom;

    /** Nom de l'entité métier ciblée (ex: "EMPLOYE", "NOTE_SERVICE", "ENGAGEMENT"). */
    private String entityName;

    /** Identifiant technique de l'entité métier ciblée. */
    private String entityId;

    /** Identifiant de l'employé initiateur (Maker). */
    private UUID initiateurEmployeId;

    /** Matricule de l'employé initiateur (ex: "SDP-2026-0001"). */
    private String initiateurEmployeMatricule;

    /** Nom complet de l'employé initiateur. */
    private String initiateurEmployeNom;

    /** Identifiant du compte utilisateur de l'initiateur. */
    private UUID initiateurId;

    /** Nom complet de l'utilisateur initiateur. */
    private String initiateurNom;

    /** Statut global d'avancement de l'instance (EN_COURS, APPROUVE, REJETE, SUSPENDU, ANNULE). */
    private StatutWorkflowInstance statut;

    /** Code de l'étape courante active (ex: "VISA_DAF"). */
    private String etapeCouranteCode;

    /** Intitulé de l'étape courante active. */
    private String etapeCouranteIntitule;

    /** Horodatage du déclenchement du circuit. */
    private Instant dateInitiation;

    /** Horodatage de la clôture définitive le cas échéant. */
    private Instant dateCloture;

    /** Liste ordonnée de toutes les tâches associées à cette instance (traitées ou en attente). */
    private List<WorkflowTacheResponse> taches;

    /** Domaine du circuit suivi. */
    private WorkflowDomaine domaine;

    /** Version du circuit suivie par ce dossier. */
    private Integer definitionVersion;

    /** Instance d'essai, lancée depuis l'administration des circuits, sans objet métier. */
    private boolean essai;

    /** Étapes du circuit, dans l'ordre, avec leur état pour ce dossier. */
    private List<EtapeInstance> etapes;

    /** Journal du dossier, du plus ancien au plus récent. */
    private List<EvenementInstance> historique;

    /** Ce que le dossier écrira, ou a écrit, à sa fin : entités saisies, champs modifiés. */
    private List<OperationEnAttenteResponse> operationsEnAttente;

    /** Doublon probable maintenu par l'auteur de la demande : motif et ressemblances. */
    private DoublonSignaleResponse doublonSignale;

    /** Ce sur quoi porte le circuit suivi. */
    private String entiteCircuit;

    /** État d'une étape pour un dossier. */
    public enum EtatEtape { VALIDEE, EN_COURS, EN_PAUSE, REJETEE, A_VENIR }

    /**
     * Une étape du circuit vue depuis le dossier.
     *
     * @param valideurs personnes ou postes à qui l'étape revient (tâches créées), vide tant qu'elle n'est pas atteinte
     */
    public record EtapeInstance(UUID id, Integer ordre, String code, String intitule, String typeEtape,
                                EtatEtape etat, List<String> valideurs) {
    }

    /**
     * Une ligne du journal du dossier.
     *
     * @param acteurNom personne qui a agi ; « Système » pour le moteur
     */
    public record EvenementInstance(UUID id, ActionWorkflowAudit action, WorkflowDecision decision, String etapeCode,
                                    String etapeIntitule, UUID acteurId, String acteurNom, String commentaire,
                                    Instant horodatage) {
    }
}
