package com.sodepa.erp.workflow.presentation.requests;

import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.ActionDepassementSla;
import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.infrastructure.entities.PolitiqueValidation;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Requête pour créer une nouvelle définition de workflow avec ses étapes et validateurs.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreerWorkflowDefinitionRequest {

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
     * Champ domaine : domaine utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
    private WorkflowDomaine domaine;

    /**
     * Ce sur quoi porte le circuit : un type d'entité (TIERS…), OPERATION ou
     * DOCUMENT_GED. Absent : opération métier. Le domaine d'un type se déduit ;
     * il ne se choisit que pour OPERATION et DOCUMENT_GED.
     */
    private String entite;

    /**
     * Identifiant unique technique (UUID) de l'élément metier associé.
     */
    private UUID metierId;

    /** Opération sous circuit que valide ce circuit, s'il porte sur OPERATION ; vide : aucune. */
    private String operation;

    /**
     * Code normalisé unique identifiant metierCode dans le référentiel SODEPA.
     */
    private String metierCode;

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
     * de créer. Absent ou vide : quiconque a déjà ce droit.
     */
    private List<LanceurRequest> lanceurs;

    /**
     * Indicateur d'activation opérationnelle (true si actif, false si archivé/désactivé) dans le cadre des opérations SODEPA.
     */
    @Builder.Default
    private Boolean actif = Boolean.TRUE;

    public boolean isActif() {
        return !Boolean.FALSE.equals(actif);
    }

    /** Pourquoi maintenir la création malgré un circuit ressemblant (même cible, même intitulé). */
    @jakarta.validation.constraints.Size(max = 1000)
    private String motifDoublon;

    /**
     * Champ etapes : etapes utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
    private List<CreerEtapeDefinitionRequest> etapes;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreerEtapeDefinitionRequest {
    /**
     * Champ ordre : ordre utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @NotNull
        private Integer ordre;

    /**
     * Intitulé officiel ou désignation dans le cadre des opérations SODEPA.
     */
        @NotBlank
        private String intitule;

    /**
     * Consignes ou description détaillée de l'étape dans le Studio Visuel.
     */
        private String description;

    /**
     * Champ typeEtape : type etape utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @NotNull
        private TypeEtapeWorkflow typeEtape;

    /**
     * Champ politiqueValidation : politique validation utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @Builder.Default
        private PolitiqueValidation politiqueValidation = PolitiqueValidation.ONLY_ONE_CAN_VALIDATE;

    /**
     * Champ strategieAssignation : strategie assignation utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        private StrategieAssignation strategieAssignation;
    /**
     * Champ valeurAssignation : valeur assignation utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        private String valeurAssignation;
    /**
     * Champ delaiSlaHeures : delai sla heures utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        private Integer delaiSlaHeures;
        /**
         * Mode d'action exigé pour la validation de cette étape (fichiers/champs/rien/optionnel).
         */
        @Builder.Default
        private ValidationStepActionMode modeActionValidation = ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE;

    /**
     * Champ actionDepassementSla : action depassement sla utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @Builder.Default
        private ActionDepassementSla actionDepassementSla = ActionDepassementSla.RELANCE_EMAIL;


    /**
     * Champ acteurs : acteurs utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        private List<CreerActeurDefinitionRequest> acteurs;

        /** Type d'entité que le valideur de l'étape saisit, créée à la fin du circuit ; absent : aucune. */
        private String entiteACreer;

        /** Champs de l'entité à créer rendus obligatoires en plus de ceux du formulaire. */
        private List<String> champsCreationObligatoires;

        /** Champs de l'entité à créer saisis à l'étape, en plus de ceux qu'impose le formulaire ; absent : tous. */
        private List<String> champsCreationSaisis;

        /** Étape active ; absente = active. Une étape désactivée se garde sans être suivie. */
        @Builder.Default
        private Boolean actif = Boolean.TRUE;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreerActeurDefinitionRequest {
    /**
     * Champ intituleAction : intitule action utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @NotBlank
        private String intituleAction;

    /**
     * Identifiant unique de l'employé concerné dans le cadre des opérations SODEPA.
     */
        private UUID employeId;
    /**
     * Identifiant unique technique (UUID) de l'élément utilisateur associé.
     */
        private UUID utilisateurId;
    /**
     * Identifiant unique technique (UUID) de l'élément uniteorganisationnelle associé.
     */
        private UUID uniteOrganisationnelleId;
        private UUID posteId;

    /**
     * Champ strategieAssignation : strategie assignation utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @NotNull
        private StrategieAssignation strategieAssignation;

        private String valeurAssignation;


    /**
     * Champ obligatoire : obligatoire utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @Builder.Default
        private Boolean obligatoire = true;

    /**
     * Champ delaiSlaHeures : delai sla heures utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        private Integer delaiSlaHeures;
        /**
         * Mode d'action exigé pour cet acteur (hérite du mode de l'étape s'il est omis).
         */
        private ValidationStepActionMode modeActionValidation;

       private Map<String, Object> fields;

    /**
     * Champ actionDepassementSla : action depassement sla utilisé pour le pilotage et le suivi dans CreerWorkflowDefinitionRequest.
     */
        @Builder.Default
        private ActionDepassementSla actionDepassementSla = ActionDepassementSla.RELANCE_EMAIL;

    /**
     * Indicateur d'activation opérationnelle (true si actif, false si archivé/désactivé) dans le cadre des opérations SODEPA.
     */
        @Builder.Default
        private Boolean actif = true;
    }
}
