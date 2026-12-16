package com.sodepa.erp.workflow.presentation.responses;

import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import lombok.*;

import java.util.List;
import java.util.UUID;

/**
 * Objet de transfert de données (DTO) représentant un modèle de circuit de validation
 * et l'intégralité de ses étapes configurées avec leurs acteurs attendus.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WorkflowDefinitionResponse {

    /** Identifiant unique universel du circuit. */
    private UUID id;

    /** Identifiant de l'opération métier associée le cas échéant. */
    private UUID metierId;

    /** Code de l'opération métier associée (ex: "RECRUITMENT"). */
    private String metierCode;

    /** Titre de l'opération métier associée. */
    private String metierTitle;

    /** Identifiant de l'unité organisationnelle propriétaire. */
    private UUID uniteOrganisationnelleId;

    /** Intitulé de l'unité organisationnelle propriétaire. */
    private String uniteOrganisationnelleNom;

    /** Code fonctionnel unique (ex: "WF-INFO-MEMO"). */
    private String code;

    /** Intitulé lisible du circuit. */
    private String intitule;

    /** Description détaillée des objectifs et règles du circuit. */
    private String description;

    /** Domaine fonctionnel (BUDGET, RH, GOUVERNANCE, etc.). */
    private WorkflowDomaine domaine;

    /** Ce sur quoi porte le circuit : type d'entité, OPERATION, DOCUMENT_GED ou TOUS_TYPES. */
    private String entite;

    private String entiteLibelle;

    /** L'entité ne change plus : le circuit a déjà été mis en service. */
    private boolean entiteFigee;

    /** Opération sous circuit que valide ce circuit, et son libellé. */
    private String operation;

    private String operationLibelle;

    /** Numéro de version du circuit. */
    private Integer version;

    /** Indicateur d'état actif ou inactif. */
    private boolean actif;

    /** Permission exigée pour initier le circuit (Maker) ; absente, tout compte actif peut l'initier. */
    private Permissions permissionInitiatrice;

    /** Qui peut lancer le circuit ; vide : quiconque a déjà le droit de créer. */
    private List<LanceurResponse> lanceurs;

    /** Un poste, un compte ou une unité : un seul des trois identifiants est renseigné. */
    public record LanceurResponse(UUID posteId, UUID utilisateurId, UUID uniteOrganisationnelleId, String libelle) {
    }

    /** Code commun à toutes les versions du circuit (sans la marque d'archive). */
    private String codeCircuit;

    /** Ancienne version, gardée pour les dossiers qui l'ont suivie : elle ne se modifie plus. */
    private boolean archive;

    /** Création de cette version du circuit. */
    private java.time.Instant dateCreation;

    /** Dossiers en cours ou suspendus sur cette version ; rempli dans la liste et le détail. */
    private Long nombreInstancesOuvertes;

    /** Liste ordonnée des étapes constitutives de ce workflow. */
    private List<WorkflowEtapeResponse> etapes;

    /** Demande qui attend sa validation sur ce circuit, qui ne change pas d'ici là ; absente sinon. */
    private DemandeEnAttente demandeEnAttente;

    /**
     * @param demandeId  la demande
     * @param operation  CIRCUIT_ACTIVER, CIRCUIT_DESACTIVER ou CIRCUIT_MODIFIER
     * @param libelle    ce que demande la demande
     * @param instanceId le dossier qui la porte, pour l'ouvrir
     * @param soumiseLe  quand elle a été faite
     */
    public record DemandeEnAttente(UUID demandeId, String operation, String libelle, UUID instanceId,
                                   java.time.Instant soumiseLe) {
    }

    /**
     * DTO représentant une étape au sein de la réponse de définition de workflow.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WorkflowEtapeResponse {

        /** Identifiant unique de l'étape. */
        private UUID id;

        /** Numéro d'ordre séquentiel (1, 2, 3...). */
        private Integer ordre;

        /** Code technique de l'étape. */
        private String codeEtape;

        /** Intitulé lisible affiché à l'utilisateur. */
        private String intitule;

        /** Consignes ou description détaillée de l'étape. */
        private String description;

        /** Typologie d'étape (VALIDATION_HUMAINE, SIGNATURE_ELECTRONIQUE, etc.). */
        private String typeEtape;

        /** Règle de consensus (ONLY_ONE_CAN_VALIDATE, EVERY_BODY_CAN_VALIDATE, MUST_HAVE_MAJORITY). */
        private String politiqueValidation;

        /** Stratégie de désignation par défaut de l'approbateur. */
        private String strategieAssignation;

        /** Valeur de ciblage associée à la stratégie d'assignation. */
        private String valeurAssignation;

        /** Délai limite de traitement alloué en heures (SLA). */
        private Integer delaiSlaHeures;

        /** Mesure corrective automatique en cas de dépassement SLA. */
        private String actionDepassementSla;
        /** Mode d'action exigé ou permis pour la validation. */
        private String modeActionValidation;

        /** Autorisation d'ajouter un document justificatif. */
        private Boolean autoriserAjoutFichier;

        /** Obligation de joindre un fichier pour valider. */
        private Boolean fichierValidationObligatoire;

        /** Autorisation de modifier des champs. */
        private Boolean autoriserModificationChamps;

        /** Obligation de modifier des champs. */
        private Boolean modificationChampsObligatoire;

        /** Liste des champs autorisés à la modification. */
        private String champsModifiablesAutorises;

        /** Indicateur d'étape active ou suspendue. */
        private boolean actif;

        /** Type d'entité que le valideur de l'étape saisit ; absent : aucune. */
        private String entiteACreer;

        private String entiteACreerLibelle;

        /** Champs de l'entité à créer rendus obligatoires en plus de ceux du formulaire. */
        private List<String> champsCreationObligatoires;

        /** Champs de l'entité à créer saisis à l'étape, en plus de ceux qu'impose le formulaire ; absent : tous. */
        private List<String> champsCreationSaisis;

        /** Liste des acteurs attendus configurés sur cette étape. */
        private List<WorkflowEtapeActeurResponse> acteurs;
    }

    /**
     * DTO représentant un acteur / validateur configuré sur une étape.
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WorkflowEtapeActeurResponse {

        /** Identifiant unique de la configuration de l'acteur. */
        private UUID id;

        /** Libellé de l'action attendue (ex: "Visa Budgétaire"). */
        private String intituleAction;

        /** Identifiant de l'employé nommé s'il est désigné. */
        private UUID employeId;

        /** Matricule de l'employé nommé. */
        private String employeMatricule;

        /** Nom complet de l'employé nommé. */
        private String employeNom;

        /** Identifiant de l'utilisateur technique s'il est renseigné. */
        private UUID utilisateurId;

        /** Nom complet de l'utilisateur technique. */
        private String utilisateurNom;

        /** Unité organisationnelle exigée pour cet acteur. */
        private UUID uniteOrganisationnelleId;

        /** Nom de l'unité organisationnelle exigée. */
        private String uniteOrganisationnelleNom;

        /** Identifiant du poste cible s'il est configuré. */
        private UUID posteId;

        /** Code du poste cible s'il est configuré. */
        private String posteCode;

        /** Intitulé du poste cible s'il est configuré. */
        private String posteIntitule;

        /** Stratégie d'assignation dynamique. */
        private String strategieAssignation;

        /** Valeur cible d'assignation (rôle, poste, etc.). */
        private String valeurAssignation;

        /** Indicateur d'obligation (true = REQUIRED, false = OPTIONAL). */
        private boolean obligatoire;

        /** Délai SLA spécifique en heures pour cet acteur. */
        private Integer delaiSlaHeures;
        /** Mode d'action exigé ou permis pour la validation. */
        private String modeActionValidation;

        /** Champs que ce valideur peut ou doit modifier : clé → {type, libelle, obligatoire, valeursPossibles, reference}. */
        private java.util.Map<String, Object> fields;

        /** Autorisation d'ajouter un document justificatif. */
        private Boolean autoriserAjoutFichier;

        /** Obligation de joindre un fichier pour valider. */
        private Boolean fichierValidationObligatoire;

        /** Autorisation de modifier des champs. */
        private Boolean autoriserModificationChamps;

        /** Obligation de modifier des champs. */
        private Boolean modificationChampsObligatoire;

        /** Liste des champs autorisés à la modification. */
        private String champsModifiablesAutorises;

        /** Indicateur si ce validateur est actif ou désactivé. */
        private boolean actif;
    }
}
