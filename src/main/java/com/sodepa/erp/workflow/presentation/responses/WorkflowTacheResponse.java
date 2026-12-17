package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDecision;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import lombok.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO) représentant une tâche d'approbation individuelle.
 * Alimente notamment la corbeille de tâches / to-do list des valideurs dans l'ERP SODEPA.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowTacheResponse {

    /** Identifiant unique de la tâche. */
    private UUID id;

    /** Identifiant de l'instance de workflow dont relève cette tâche. */
    private UUID instanceId;

    /** Identifiant de la définition de l'acteur d'étape lié. */
    private UUID acteurDefinitionId;

    /** Domaine du circuit (celui de sa définition) : sert au filtre de la boîte de réception. */
    private WorkflowDomaine domaine;

    /** Intitulé du circuit de validation. */
    private String definitionIntitule;

    /** Intitulé précis de l'action attendue (ex: "Visa Budgétaire DAF"). */
    private String intituleAction;

    /** Poids de l'action : true = obligatoire (bloquant), false = consultatif/optionnel. */
    private boolean obligatoire;

    /** Type de l'entité métier ciblée (ex: "ENGAGEMENT_BUDGETAIRE", "ORDRE_MISSION", "EMPLOYE"). */
    private String entityName;

    /** Clé primaire de l'entité métier ciblée. */
    private String entityId;

    /** Code technique de l'étape de validation. */
    private String etapeCode;

    /** Intitulé lisible de l'étape. */
    private String etapeIntitule;

    /** Identifiant de l'employé assigné (Clé métier centrale). */
    private UUID assigneAEmployeId;

    /** Matricule de l'employé assigné. */
    private String assigneAEmployeMatricule;

    /** Nom complet de l'employé assigné. */
    private String assigneAEmployeNom;

    /** Intitulé du poste de l'employé assigné. */
    private String assigneAEmployePoste;

    /** Identifiant du compte utilisateur assigné à la tâche (Liaison technique). */
    private UUID assigneAId;

    /** Nom et prénom complets du compte utilisateur assigné. */
    private String assigneANom;

    /** Statut actuel de la tâche (EN_ATTENTE, APPROUVEE, REJETEE, DELEGUEE, EXPIREE). */
    private StatutWorkflowTache statut;

    /** Décision prise par l'approbateur (APPROUVE, REJETE, DEMANDE_REVISION). */
    private WorkflowDecision decision;

    /** Commentaire ou motivation déposée par l'approbateur. */
    private String commentaire;

    /** Horodatage de création et d'attribution de la tâche. */
    private Instant dateCreation;

    /** Date et heure limites de traitement selon le délai SLA. */
    private Instant dateEcheance;

    /** Horodatage effectif de soumission de la décision. */
    private Instant dateDecision;

    /** Liste des champs autorisés à la modification. */
    private String champsModifiablesAutorises;

    /** Mode d'action exigé pour valider cette tâche. */
    private ValidationStepActionMode modeActionValidation;

    /** URI du document justificatif téléversé lors du traitement de cette tâche. */
    private String pieceJointeUri;

    /** Données JSON sérialisées des attributs modifiés sur cette tâche. */
    private String champsModifiesJson;

    /** Données JSON structurées stockées sur la tâche (pièce jointe, champs modifiés). */
    private Map<String, Object> currentData;

    /**
     * Vrai si la personne connectée peut décider cette tâche depuis le détail
     * de l'instance : elle lui revient, ou elle détient la substitution, sans
     * être l'auteur du dossier. Rempli seulement dans le détail d'une instance ;
     * le serveur refait le contrôle à la décision.
     */
    private Boolean peutDecider;

    /** Rang de l'étape parmi les étapes actives du circuit (1 = première). */
    private Integer etapeOrdre;

    /** Nombre d'étapes actives du circuit. */
    private Integer totalEtapesActives;

    /** Auteur de la demande (employé s'il est connu, sinon compte), à ne pas confondre avec le valideur. */
    private String initiateurNom;

    /** Unité de l'auteur de la demande. */
    private String uniteOrganisationnelleNom;

    /** Approuver exige de joindre un document justificatif (fichier téléversé avec la décision). */
    private Boolean fichierObligatoire;

    /** Un document justificatif peut accompagner l'approbation. */
    private Boolean fichierPermis;

    /** Approuver exige de modifier au moins un champ du dossier. */
    private Boolean modificationObligatoire;

    /**
     * Champs que le valideur peut renseigner en approuvant, avec leur type et leur valeur actuelle ;
     * ceux marqués obligatoires doivent l'être. Rempli pour une tâche en attente.
     */
    private List<ChampModifiableResponse> champsModifiables;

    /** Étape de création : l'entité que le valideur saisit en approuvant ; absente sinon. */
    private FormulaireCreationResponse entiteACreer;

    /** Ce que le dossier écrira à sa fin (entités saisies, champs modifiés), en lecture seule. */
    private List<OperationEnAttenteResponse> operationsEnAttente;

    /** Doublon probable maintenu par l'auteur de la demande : motif et ressemblances. */
    private DoublonSignaleResponse doublonSignale;

    /** Demande sur un circuit : le circuit en service et ce qui est proposé, côte à côte. */
    private ComparaisonCircuitResponse comparaisonCircuit;

    /** Tâche de correction : l'initiateur peut corriger les entités en attente. */
    private Boolean correctionEnAttentePossible;
}
