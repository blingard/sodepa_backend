package com.sodepa.erp.workflow.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.inputs.MakerCheckerMessageInput;
import com.sodepa.erp.audit.application.inputs.WorkflowEventMessageInput;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.notification.application.SendNotificationInput;
import com.sodepa.erp.notification.infrastructure.entities.CanalNotification;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.DelegationPouvoirRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.PosteRepository;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.repo.EmployeRepository;
import com.sodepa.erp.share.CodeSequenceService;
import com.sodepa.erp.share.MakerCheckerMapper;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.MakerCheckerSmartOutput;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.CodeGenerator;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.PageableRecord;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandler;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandlerRegistry;
import com.sodepa.erp.workflow.infrastructure.entities.*;
import com.sodepa.erp.workflow.infrastructure.repo.*;
import com.sodepa.erp.workflow.presentation.requests.*;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.SyntheseBoiteReceptionResponse;
import com.sodepa.erp.workflow.presentation.responses.SyntheseCircuitsResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowMetierResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowTacheResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service applicatif principal du Moteur de Workflow Universel SODEPA.
 * <p>
 * Ce service orchestre l'ensemble du cycle de vie des circuits d'approbation transverses :
 * <ul>
 *   <li>Référentiel dynamique des opérations métiers ({@link WorkflowMetierEntity}) évitant tout code en dur</li>
 *   <li>Centrage sur l'employé ({@link EmployeEntity}) et son unité organisationnelle</li>
 *   <li>Obligation stricte de paramétrage de workflow par unité opérationnelle</li>
 *   <li>Bypass de sécurité pour la gouvernance et les superviseurs (DG, DAF, PCA, Administrateurs)</li>
 *   <li>Contrôle d'éligibilité du Maker en amont (rôles et postes autorisés)</li>
 *   <li>Génération en parallèle des tâches pour les acteurs multiples d'une étape</li>
 *   <li>Évaluation dynamique de complétion d'étape (validateurs obligatoires 'REQUIRED' vs optionnels)</li>
 *   <li>Protection étanche contre la modification croisée et respect du principe 'Need-to-Know'</li>
 *   <li>Enregistrement systématique dans la piste d'audit infalsifiable</li>
 *   <li>Publication d'événements Spring découplés lors de la clôture complète d'un circuit</li>
 * </ul>
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowService {

    /** Référentiel des requêtes Maker-Checker de transition / portage direct. */
    private final MakerCheckerRequestJpaRepo makerCheckerRequestRepo;

    /** Pour marquer une demande expirée hors de la transaction de l'appelant (voir {@link #validate}). */
    private final PlatformTransactionManager transactionManager;

    /** Mapper Maker-Checker pour les réponses DTO. */
    private final MakerCheckerMapper makerCheckerMapper;

    /** Service de publication des événements d'audit Maker-Checker vers RabbitMQ. */
    private final AuditEventPublisher auditEventPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private com.sodepa.erp.comptabilite.generale.infrastructure.adapter.user.UserAdapterInterface userAdapterInterface;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private CodeSequenceService codeSequenceService;

    /** Qui peut lancer un circuit. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.sodepa.erp.workflow.application.lanceurs.ReglesLanceurs reglesLanceurs;

    /** Opérations sous circuit : droit du valideur final. Dépendance circulaire, résolue tard. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private com.sodepa.erp.workflow.application.operations.CatalogueOperations catalogueOperations;

    /** Actions sur les circuits en service, soumises à validation. Dépendance circulaire, résolue tard. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits> gouvernanceCircuits;

    /** Ce que change une demande sur un circuit, pour son valideur. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.sodepa.erp.workflow.application.gouvernance.ComparaisonCircuits> comparaisonCircuits;

    /** Contrôle unique des créations : ses règles relisent ce service, résolu tard. */
    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<com.sodepa.erp.workflow.application.creation.CreationsSousCircuit> creationsSousCircuit;

    @Value("${app.duration:30}")
    private Long makerCheckerDurationDays;

    /** Référentiel des opérations / métiers du workflow. */
    private final WorkflowMetierRepository workflowMetierRepository;

    /** Référentiel des définitions et modèles de circuits de validation. */
    private final WorkflowDefinitionRepository workflowDefinitionRepository;

    /** Référentiel des étapes configurées pour chaque circuit. */
    private final WorkflowEtapeDefinitionRepository workflowEtapeRepository;

    /** Référentiel des acteurs configurés sur les étapes. */
    private final WorkflowEtapeActeurDefinitionRepository workflowEtapeActeurRepository;

    /** Référentiel des instances concrètes de circuits en cours ou terminés. */
    private final WorkflowInstanceRepository workflowInstanceRepository;

    /** Référentiel des tâches individuelles attribuées aux valideurs. */
    private final WorkflowTacheRepository workflowTacheRepository;

    /** Référentiel de la piste d'audit et d'immuabilité des actions. */
    private final WorkflowHistoriqueAuditRepository workflowHistoriqueAuditRepository;

    /** Référentiel des utilisateurs et comptes techniques du système. */
    private final UserRepository userRepository;

    /** Référentiel des employés SODEPA (clé métier centrale). */
    private final EmployeRepository employeRepository;

    /** Moteur Jackson pour la sérialisation des métadonnées de contexte en JSON. */
    private final ObjectMapper objectMapper;

    /** Émetteur d'événements applicatifs Spring pour le découplage événementiel. */
    private final ApplicationEventPublisher eventPublisher;

    /** Référentiel des unités organisationnelles SODEPA. */
    private final UniteOrganisationnelleRepository uniteRepository;

    /** Référentiel des postes organisationnels SODEPA. */
    private final PosteRepository posteRepository;

    /** Gestionnaire d'audit analytique ClickHouse (OLAP). */
    private final ClickHouseManager clickHouseManager;

    private final UtilsService utilsService;

    private final NotificationService notificationService;

    private final MinioService minioService;

    private final DelegationPouvoirRepository delegationPouvoirRepository;

    private final WorkflowEntityHandlerRegistry entityHandlerRegistry;

    private final WorkflowStateService workflowStateService;

    private final WorkflowSnapshotMerger workflowSnapshotMerger;

    /** Refuse une dernière étape dont un valideur ne pourrait pas appliquer la décision. */
    private final ControleDerniereEtapeCircuit controleDerniereEtape;

    /** Postes occupés : le poste d'un employé se lit dans son affectation active (RG-HAB-004). */
    private final PostesOccupes postesOccupes;

    /** Désigne le valideur d'une étape : le poste d'abord. */
    private final DesignationValideur designationValideur;

    /** Ce sur quoi un circuit peut porter, et les types qu'une étape peut créer. */
    private final com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit catalogueEntites;

    /** Règles des circuits qui portent sur une entité ou en créent. */
    private final com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit reglesEntite;

    /** Entités saisies et champs modifiés, écrits à la fin du circuit. */
    private final com.sodepa.erp.workflow.application.creation.OperationsEnAttente operationsEnAttente;

    private PosteEntity posteDe(EmployeEntity employe) {
        return employe == null ? null : postesOccupes.posteActuel(employe.getId()).orElse(null);
    }

    private String resolveActorPoste(EmployeEntity emp, WorkflowTaskEntity task) {
        PosteEntity posteEmploye = posteDe(emp);
        if (posteEmploye != null) {
            return posteEmploye.getCodePoste() != null ? posteEmploye.getCodePoste() : posteEmploye.getIntitule();
        }
        if (task != null && task.getAssignePoste() != null) {
            return task.getAssignePoste().getCodePoste() != null ? task.getAssignePoste().getCodePoste() : task.getAssignePoste().getIntitule();
        }
        return null;
    }

    private void initierEtatWorkflow(
            WorkflowInstanceEntity instance,
            MakerCheckerOperationType explicitOpType,
            Map<String, Object> initialPayload,
            UtilisateurEntity userInitiateur,
            EmployeEntity empInitiateur
    ) {
        String opType = explicitOpType != null ? explicitOpType.name() : "WORKFLOW";
        String userId = userInitiateur != null ? userInitiateur.getId().toString() : null;
        String username = userInitiateur != null ? userInitiateur.getUsername() : null;
        String poste = resolveActorPoste(empInitiateur, null);
        workflowStateService.recordInitiation(instance, opType, initialPayload, userId, username, poste);
        workflowInstanceRepository.save(instance);
    }

    private void auditClickHouseAsync(WorkflowEventMessageInput input) {
        if (clickHouseManager == null) return;
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            try {
                clickHouseManager.saveWorkflowEvent(input);
            } catch (Exception e) {
                log.warn("Impossible d'enregistrer l'événement de workflow dans ClickHouse: {}", e.getMessage());
            }
        });
    }

    /**
     * Démarre une instance de workflow à partir du code de l'OPÉRATION MÉTIER (ex: "RECRUITMENT", "SERVICE_MEMO")
     * et de l'EMPLOYÉ initiateur, sans aucun code de workflow écrit en dur.
     *
     * @param request Requête contenant le code métier, l'employé initiateur et l'entité cible.
     * @return DTO représentant l'instance nouvellement instanciée.
     * @throws IllegalArgumentException Si l'opération métier ou l'employé est introuvable.
     * @throws SecurityException        Si l'opération est réservée à une autre unité ou si l'employé n'est pas éligible Maker.
     * @throws IllegalStateException    Si l'unité de l'employé ne possède aucun circuit configuré pour ce métier (Obligation stricte).
     */
    @Transactional
    public WorkflowInstanceResponse demarrerWorkflowMetier(DemarrerWorkflowMetierRequest request) {
        // 1. Résolution de l'employé initiateur. L'éligibilité (étape 5) se vérifie
        // sur la personne connectée : initier pour un autre employé est une
        // substitution, comme dans demarrerWorkflow, avec sa permission et sa trace.
        UUID currentUserId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        EmployeEntity employe;
        boolean pourLeCompteDAutrui = false;
        if (currentUserId != null && !aLaPermission(utilsService.getCurrentUserData(), Permissions.WORKFLOW_SUBSTITUTION)) {
            employe = employeRepository.findByUtilisateurId(currentUserId)
                    .orElseThrow(() -> new ConflitMetierException("Aucun dossier du personnel n'est rattaché à votre compte : impossible d'initier une opération."));
        } else {
            employe = employeRepository.findById(request.getEmployeId())
                    .orElseThrow(() -> new RessourceIntrouvableException("Employé initiateur introuvable avec l'ID: " + request.getEmployeId()));
            pourLeCompteDAutrui = currentUserId != null && (employe.getUtilisateur() == null
                    || !currentUserId.equals(employe.getUtilisateur().getId()));
        }

        UniteOrganisationnelleEntity unite = employe.getUniteOrganisationnelle();
        if (unite == null) {
            throw new ConflitMetierException("L'employé " + employe.getMatricule() + " n'est rattaché à aucune unité organisationnelle");
        }

        // 2. Résolution de l'opération métier
        WorkflowMetierEntity metier = workflowMetierRepository.findByCode(request.getCodeMetier().trim())
                .orElseThrow(() -> new RessourceIntrouvableException("Opération métier introuvable avec le code: " + request.getCodeMetier()));

        if (!metier.isActive()) {
            throw new ConflitMetierException("L'opération métier [" + metier.getTitle() + "] est actuellement désactivée");
        }

        // 3. Vérification d'exclusivité métier (si non transversal)
        if (!metier.isTransversal() && metier.getAuthorizedUnit() != null) {
            if (!unite.getId().equals(metier.getAuthorizedUnit().getId())) {
                throw new AccesRefuseException("L'opération métier [" + metier.getTitle()
                        + "] est strictement réservée à l'unité [" + metier.getAuthorizedUnit().getIntitule()
                        + "]. Votre unité actuelle est [" + unite.getIntitule() + "].");
            }
        }

        // 4. Résolution du workflow paramétré pour cette unité spécifique (Obligation stricte - Choix A2)
        WorkflowDefinitionEntity def = workflowDefinitionRepository
                .findByMetierIdAndUniteOrganisationnelleIdAndActifTrue(metier.getId(), unite.getId())
                .or(() -> workflowDefinitionRepository.findByMetierCodeAndUniteId(metier.getCode(), unite.getId()))
                .orElseThrow(() -> new ConflitMetierException("Aucun circuit de validation n'est configuré pour l'opération ["
                        + metier.getTitle() + "] dans l'unité [" + unite.getIntitule()
                        + "]. Veuillez paramétrer le workflow de votre unité avant de continuer."));

        // 5. Contrôle d'éligibilité du Maker
        UtilisateurEntity userInitiateur = employe.getUtilisateur();
        if (userInitiateur == null) {
            throw new ConflitMetierException("L'employé initiateur " + employe.getMatricule() + " ne possède pas de compte utilisateur.");
        }
        verifierEligibiliteMaker(def.getCode());

        // 6. Extraction de la première étape active
        WorkflowEtapeDefinitionEntity premiereEtape = workflowEtapeRepository
                .findByWorkflowDefinitionIdOrderByOrdreAsc(def.getId()).stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .findFirst()
                .orElseThrow(() -> new ConflitMetierException("Le circuit de validation [" + def.getCode() + "] ne possède aucune étape active configurée"));

        // 7. Sérialisation du contexte / snapshot initial en JSON
        Map<String, Object> initialPayload = workflowSnapshotMerger.combineInitialPayload(
                request.getContexte(), request.getInitialData());
        String contexteJson = workflowSnapshotMerger.toJson(initialPayload);

        // 8. Création de l'instance liée à l'employé et à son unité
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .entityName(request.getEntityName())
                .entityId(request.getEntityId())
                .initiateurEmploye(employe)
                .initiateur(userInitiateur)
                .uniteOrganisationnelle(unite)
                .statut(StatutWorkflowInstance.EN_COURS)
                .etapeCourante(premiereEtape)
                .donneesContexte(contexteJson)
                .dateInitiation(Instant.now())
                .build();

        instance = workflowInstanceRepository.save(instance);
        initierEtatWorkflow(instance, request.getOperationType(), initialPayload, userInitiateur, employe);

        // 9. Génération en parallèle des tâches pour les acteurs de la première étape
        createNextStepTask(instance, premiereEtape);
        sendNotificationToNextStep(Collections.singleton(premiereEtape), instance);

        // 10. Audit immuable
        UUID acteurAuditId = userInitiateur != null ? userInitiateur.getId() : employe.getId();
        enregistrerAudit(instance, premiereEtape.getCodeEtape(), acteurAuditId, ActionWorkflowAudit.INITIATION, null,
                "Initiation de l'opération [" + metier.getTitle() + "] par l'employé " + employe.getMatricule() + " (" + unite.getIntitule() + ")");
        if (pourLeCompteDAutrui) {
            tracerSubstitution(instance, premiereEtape.getCodeEtape(), currentUserId,
                    "Opération initiée pour le compte de l'employé " + employe.getMatricule());
        }

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .instanceId(instance.getId())
                .metierCode(metier.getCode())
                .definitionId(def.getId())
                .etapeId(premiereEtape.getId())
                .employeId(employe.getId())
                .matricule(employe.getMatricule())
                .userId(userInitiateur != null ? userInitiateur.getId().toString() : null)
                .username(userInitiateur != null ? userInitiateur.getUsername() : null)
                .uniteId(unite.getId())
                .actionType("DEMARRAGE_WORKFLOW")
                .decision("INITIE")
                .commentaire("Initiation par " + employe.getMatricule() + " (" + unite.getIntitule() + ")")
                .payload(contexteJson)
                .timestamp(java.time.LocalDateTime.now())
                .build());

        log.info("Workflow opération [{}] démarré pour l'employé {} ({}) - Instance: {}",
                metier.getCode(), employe.getMatricule(), unite.getIntitule(), instance.getId());

        return mapToInstanceResponse(instance);
    }

    /**
     * Démarre une instance de workflow pour une entité métier quelconque (Convergence universelle).
     * Si aucun circuit spécifique n'est paramétré, utilise ou provisionne le circuit standard de validation.
     *
     * @param entityName             Nom fonctionnel de l'entité (ex: "BANQUE", "COMPTE", "TIERS").
     * @param entityId               Identifiant technique de l'entité ciblée.
     * @param contexte               Dictionnaire des données ou modifications associées.
     * @param makerCheckerRequestId Identifiant éventuel de la requête métier liée.
     * @return L'instance de workflow créée et active.
     */
    @Transactional
    public WorkflowInstanceEntity demarrerWorkflowPourEntite(
            String entityName,
            String entityId,
            Map<String, Object> contexte,
            UUID makerCheckerRequestId
    ) {
        return demarrerWorkflowPourEntite(entityName, entityId, contexte, makerCheckerRequestId, null);
    }

    @Transactional
    public WorkflowInstanceEntity demarrerWorkflowPourEntite(
            String entityName,
            String entityId,
            Map<String, Object> contexte,
            UUID makerCheckerRequestId,
            MakerCheckerOperationType operationType
    ) {
        return demarrerWorkflowPourEntite(entityName, entityId, contexte, makerCheckerRequestId, operationType, null);
    }

    @Transactional
    public WorkflowInstanceEntity demarrerWorkflowPourEntite(
            String entityName,
            String entityId,
            Map<String, Object> contexte,
            UUID makerCheckerRequestId,
            MakerCheckerOperationType operationType,
            String preferredDefinitionCode
    ) {
        UUID currentUserId = UUID.fromString(utilsService.getCurrentUserData().userId());
        return demarrerPourInitiateur(userRepository.findById(currentUserId).orElse(null), currentUserId, entityName,
                entityId, contexte, makerCheckerRequestId, operationType, preferredDefinitionCode);
    }

    private WorkflowInstanceEntity demarrerPourInitiateur(
            UtilisateurEntity userInitiateur,
            UUID currentUserId,
            String entityName,
            String entityId,
            Map<String, Object> contexte,
            UUID makerCheckerRequestId,
            MakerCheckerOperationType operationType,
            String preferredDefinitionCode
    ) {
        EmployeEntity empInitiateur = employeRepository.findByUtilisateurId(currentUserId).orElse(null);
        UniteOrganisationnelleEntity unite = empInitiateur != null ? empInitiateur.getUniteOrganisationnelle() : null;

        // 1. Résolution du circuit adéquat (explicite, spécifique ou standard universel)
        WorkflowDefinitionEntity def = resoudreCircuitPourEntite(entityName, unite, preferredDefinitionCode);
        return demarrerSurCircuit(def, userInitiateur, currentUserId, entityName, entityId, contexte,
                makerCheckerRequestId, operationType);
    }

    /**
     * Démarre une instance sur un circuit déjà choisi : par la résolution
     * ci-dessus, ou imposé (essai d'un circuit depuis l'administration).
     */
    private WorkflowInstanceEntity demarrerSurCircuit(
            WorkflowDefinitionEntity def,
            UtilisateurEntity userInitiateur,
            UUID currentUserId,
            String entityName,
            String entityId,
            Map<String, Object> contexte,
            UUID makerCheckerRequestId,
            MakerCheckerOperationType operationType
    ) {
        EmployeEntity empInitiateur = employeRepository.findByUtilisateurId(currentUserId).orElse(null);
        UniteOrganisationnelleEntity unite = empInitiateur != null ? empInitiateur.getUniteOrganisationnelle() : null;

        // 2. Première étape obligatoire
        WorkflowEtapeDefinitionEntity premiereEtape = workflowEtapeRepository
                .findByWorkflowDefinitionIdOrderByOrdreAsc(def.getId()).stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .findFirst()
                .orElseThrow(() -> new ConflitMetierException("Le circuit [" + def.getCode() + "] ne possède aucune étape active"));

        // 3. Contexte JSON
        Map<String, Object> ctx = contexte != null ? new LinkedHashMap<>(contexte) : new LinkedHashMap<>();
        if (makerCheckerRequestId != null) {
            ctx.put("makerCheckerRequestId", makerCheckerRequestId.toString());
        }
        String contexteJson = workflowSnapshotMerger.toJson(ctx);

        // 4. Instanciation du workflow
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .entityName(entityName)
                .entityId(entityId)
                .initiateur(userInitiateur)
                .initiateurEmploye(empInitiateur)
                .uniteOrganisationnelle(unite != null ? unite : def.getUniteOrganisationnelle())
                .statut(StatutWorkflowInstance.EN_COURS)
                .etapeCourante(premiereEtape)
                .donneesContexte(contexteJson)
                .dateInitiation(Instant.now())
                .build();

        instance = workflowInstanceRepository.save(instance);
        if (makerCheckerRequestId != null) {
            UUID instanceId = instance.getId();
            makerCheckerRequestRepo.findById(makerCheckerRequestId).ifPresent(d -> {
                d.setWorkflowInstanceId(instanceId);
                makerCheckerRequestRepo.save(d);
            });
        }
        initierEtatWorkflow(instance, operationType, ctx, userInitiateur, empInitiateur);

        enregistrerAudit(instance, premiereEtape.getCodeEtape(), currentUserId, ActionWorkflowAudit.INITIATION, null,
                "Démarrage automatique du circuit de workflow pour [" + entityName + " / " + entityId + "]");

        // 5. Création des tâches de validation
        createNextStepTask(instance, premiereEtape);
        sendNotificationToNextStep(Collections.singleton(premiereEtape), instance);
        avancerSiValideeDOffice(instance, premiereEtape);

        log.info("[WORKFLOW-ENGINE] Instance {} créée et active pour entité {}/{} via circuit {}",
                instance.getId(), entityName, entityId, def.getCode());

        return instance;
    }

    private WorkflowDefinitionEntity resoudreCircuitPourEntite(String entityName, UniteOrganisationnelleEntity unite) {
        return resoudreCircuitPourEntite(entityName, unite, null);
    }

    private WorkflowDefinitionEntity resoudreCircuitPourEntite(
            String entityName, UniteOrganisationnelleEntity unite, String preferredDefinitionCode) {
        if (preferredDefinitionCode != null && !preferredDefinitionCode.isBlank()) {
            Optional<WorkflowDefinitionEntity> preferred = workflowDefinitionRepository.findByCode(preferredDefinitionCode.trim());
            if (preferred.isPresent() && preferred.get().isActif()) {
                return preferred.get();
            }
        }
        String cleanName = entityName != null ? entityName.trim().toUpperCase() : "";

        // Opération sous circuit : le circuit qui la nomme, celui de l'unité de l'auteur d'abord.
        if (com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.OPERATION.equals(cleanName)
                && preferredDefinitionCode != null && preferredDefinitionCode.trim().startsWith("WF-")) {
            Optional<WorkflowDefinitionEntity> surOperation = workflowDefinitionRepository
                    .actifsSurOperation(preferredDefinitionCode.trim().substring(3)).stream()
                    .filter(d -> d.getUniteOrganisationnelle() == null
                            || (unite != null && d.getUniteOrganisationnelle().getId().equals(unite.getId())))
                    .min(java.util.Comparator.comparing(d -> d.getUniteOrganisationnelle() == null));
            if (surOperation.isPresent()) {
                return surOperation.get();
            }
        }

        // a. Circuit qui porte sur ce type : celui de l'unité de l'auteur, sinon celui commun à toutes.
        // Jamais pour un type spécial : plusieurs circuits « Opération métier » sont en service à la fois.
        Optional<WorkflowDefinitionEntity> surEntite = (com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.estSpeciale(cleanName)
                ? java.util.stream.Stream.<WorkflowDefinitionEntity>empty()
                : workflowDefinitionRepository.actifsSurEntite(cleanName).stream())
                .filter(d -> d.getUniteOrganisationnelle() == null
                        || (unite != null && d.getUniteOrganisationnelle().getId().equals(unite.getId())))
                .min(java.util.Comparator.comparing(d -> d.getUniteOrganisationnelle() == null));
        if (surEntite.isPresent()) {
            return surEntite.get();
        }

        // a bis. Recherche par code direct
        Optional<WorkflowDefinitionEntity> specific = workflowDefinitionRepository.findByCode("WF-METIER-" + cleanName)
                .or(() -> workflowDefinitionRepository.findByCode("WF-" + cleanName))
                .or(() -> workflowDefinitionRepository.findByCode(cleanName));

        if (specific.isPresent() && specific.get().isActif()) {
            return specific.get();
        }

        if ("EXPRESSION_BESOIN".equalsIgnoreCase(cleanName)) {
            return ensureMultiStepCircuitExpressionBesoin();
        }

        // b. Recherche par métier lié
        Optional<WorkflowMetierEntity> metierOpt = workflowMetierRepository.findByCode(cleanName)
                .or(() -> workflowMetierRepository.findByCode("METIER_" + cleanName));
        if (metierOpt.isPresent()) {
            // Le circuit de l'unité de l'auteur, sinon celui commun à toutes ; jamais celui d'une autre unité.
            Optional<WorkflowDefinitionEntity> byMetier = workflowDefinitionRepository.findByMetierId(metierOpt.get().getId())
                    .stream()
                    .filter(WorkflowDefinitionEntity::isActif)
                    .filter(d -> d.getUniteOrganisationnelle() == null
                            || (unite != null && d.getUniteOrganisationnelle().getId().equals(unite.getId())))
                    .min(java.util.Comparator.comparing(d -> d.getUniteOrganisationnelle() == null));
            if (byMetier.isPresent()) {
                return byMetier.get();
            }
        }

        // c. Recherche du circuit standard universel
        Optional<WorkflowDefinitionEntity> standardOpt = workflowDefinitionRepository.findByCode("CIRCUIT_VALIDATION_STANDARD");
        if (standardOpt.isPresent()) {
            return standardOpt.get();
        }

        // d. Auto-provisioning du circuit standard universel si non encore semé
        return autoProvisionCircuitStandard();
    }

    private WorkflowDefinitionEntity autoProvisionCircuitStandard() {
        WorkflowDefinitionEntity def = WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .code("CIRCUIT_VALIDATION_STANDARD")
                .intitule("Circuit Universel de Validation Standard SODEPA")
                .description("Circuit par défaut pour toute entité nécessitant une approbation hiérarchique / directionnelle")
                .domaine(WorkflowDomaine.GOUVERNANCE)
                .version(1)
                .actif(true)
                .dateCreation(Instant.now())
                .etapes(new ArrayList<>())
                .build();

        WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .ordre(1)
                .codeEtape("WF-STD-E1")
                .intitule("Validation et Contrôle Hiérarchique")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .politiqueValidation(PolitiqueValidation.ONLY_ONE_CAN_VALIDATE)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .delaiSlaHeures(48)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .actif(true)
                .acteurs(new ArrayList<>())
                .build();

        WorkflowEtapeActeurDefinitionEntity acteur = WorkflowEtapeActeurDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .etapeDefinition(etape)
                .intituleAction("Validation et Contrôle Hiérarchique")
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .valeurAssignation("POSTE_DIRECTEUR_DAF")
                .obligatoire(true)
                .actif(true)
                .delaiSlaHeures(48)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .build();

        etape.addActeur(acteur);
        def.addEtape(etape);

        return workflowDefinitionRepository.save(def);
    }

    private WorkflowDefinitionEntity ensureMultiStepCircuitExpressionBesoin() {
        Optional<WorkflowDefinitionEntity> existing = workflowDefinitionRepository.findByCode("WF-EXPRESSION_BESOIN");
        if (existing.isPresent() && existing.get().isActif()) {
            return existing.get();
        }
        WorkflowDefinitionEntity def = WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .code("WF-EXPRESSION_BESOIN")
                .intitule("Circuit Multi-Postes de Validation des Expressions de Besoin SODEPA")
                .description("Étape 1 : Contrôle de l'imputation budgétaire + Conformité Marchés -> Étape 2 : Visa Financier DAF -> Étape 3 : Approbation Finale DG")
                .domaine(WorkflowDomaine.ACHATS)
                .version(1)
                .actif(true)
                .dateCreation(Instant.now())
                .etapes(new ArrayList<>())
                .build();

        WorkflowEtapeDefinitionEntity e1 = WorkflowEtapeDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .ordre(1)
                .codeEtape("WF-EXPRESSION_BESOIN-E1")
                .intitule("Instruction Budgétaire & Conformité Marchés")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .politiqueValidation(PolitiqueValidation.EVERY_BODY_CAN_VALIDATE)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .actif(true)
                .acteurs(new ArrayList<>())
                .build();

        PosteEntity posteBudget = posteRepository.findByCodePoste("POSTE_CHEF_BUDGET").orElse(null);
        WorkflowEtapeActeurDefinitionEntity a1Budget = WorkflowEtapeActeurDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .etapeDefinition(e1)
                // Le visa budgétaire, lui, réserve le crédit : il se demande une fois le besoin approuvé (US-BUD-241).
                .intituleAction("Contrôle de l'imputation budgétaire")
                .poste(posteBudget)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .valeurAssignation("POSTE_CHEF_BUDGET")
                // La ligne se choisit ou se corrige dans la liste des lignes imputables ; elle ne s'écrit plus en texte.
                .modeActionValidation(ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)
                .donnees(Map.of("ligneBudgetaireId", Map.of("type", "REFERENCE", "reference", "BUDGET_LIGNE_IMPUTABLE",
                        "libelle", "Ligne budgétaire")))
                .obligatoire(true)
                .actif(true)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .build();
        e1.addActeur(a1Budget);

        PosteEntity posteMarches = posteRepository.findByCodePoste("POSTE_CHEF_MARCHES").orElse(null);
        WorkflowEtapeActeurDefinitionEntity a1Marches = WorkflowEtapeActeurDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .etapeDefinition(e1)
                .intituleAction("Contrôle Conformité Marchés")
                .poste(posteMarches)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .valeurAssignation("POSTE_CHEF_MARCHES")
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .obligatoire(true)
                .actif(true)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .build();
        e1.addActeur(a1Marches);
        def.addEtape(e1);

        WorkflowEtapeDefinitionEntity e2 = WorkflowEtapeDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .ordre(2)
                .codeEtape("WF-EXPRESSION_BESOIN-E2")
                .intitule("Visa Financier Direction DAF")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .politiqueValidation(PolitiqueValidation.ONLY_ONE_CAN_VALIDATE)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .actif(true)
                .acteurs(new ArrayList<>())
                .build();

        PosteEntity posteDaf = posteRepository.findByCodePoste("POSTE_DIRECTEUR_DAF").orElse(null);
        WorkflowEtapeActeurDefinitionEntity a2Daf = WorkflowEtapeActeurDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .etapeDefinition(e2)
                .intituleAction("Visa Financier DAF")
                .poste(posteDaf)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .valeurAssignation("POSTE_DIRECTEUR_DAF")
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .obligatoire(true)
                .actif(true)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .build();
        e2.addActeur(a2Daf);
        def.addEtape(e2);

        WorkflowEtapeDefinitionEntity e3 = WorkflowEtapeDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .ordre(3)
                .codeEtape("WF-EXPRESSION_BESOIN-E3")
                .intitule("Approbation Finale Direction Générale")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .politiqueValidation(PolitiqueValidation.ONLY_ONE_CAN_VALIDATE)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .actif(true)
                .acteurs(new ArrayList<>())
                .build();

        PosteEntity posteDg = posteRepository.findByCodePoste("POSTE_DG").orElse(null);
        WorkflowEtapeActeurDefinitionEntity a3Dg = WorkflowEtapeActeurDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .etapeDefinition(e3)
                .intituleAction("Approbation Finale DG")
                .poste(posteDg)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                .valeurAssignation("POSTE_DG")
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .obligatoire(true)
                .actif(true)
                .delaiSlaHeures(24)
                .actionDepassementSla(ActionDepassementSla.RELANCE_EMAIL)
                .build();
        e3.addActeur(a3Dg);
        def.addEtape(e3);

        return workflowDefinitionRepository.save(def);
    }

    /**
     * Vérifie si un circuit actif existe et si l'utilisateur est habilité à l'initier en tant que Maker.
     */
    @Transactional(readOnly = true)
    public void verifierEligibiliteMaker(String workflowCode) {
        if (workflowCode == null || workflowCode.isBlank()) {
            throw new IllegalArgumentException("Le code de workflow est obligatoire pour la vérification du Maker");
        }

        WorkflowDefinitionEntity def = workflowDefinitionRepository.findByCode(workflowCode.trim())
                .orElseThrow(() -> new RessourceIntrouvableException("Aucun circuit de validation configuré pour le code : " + workflowCode));

        if (!def.isActif()) {
            throw new ConflitMetierException("Le circuit de validation [" + workflowCode + "] est actuellement désactivé");
        }

        UserData userData = utilsService.getCurrentUserData();

        // Aucune exemption : superviser un circuit ne donne pas le droit de l'initier.

        UtilisateurEntity utilisateur = userRepository.findById(UUID.fromString(userData.userId()))
                .orElseThrow(() -> new RessourceIntrouvableException("Utilisateur non trouvé : " + userData.userId()));

        if (!utilisateur.isActif()) {
            throw new AccesRefuseException("Le compte utilisateur " + utilisateur.getUsername() + " est inactif");
        }

        // Une permission par circuit, lue dans les habilitations effectives (poste, profils,
        // délégations), comme partout ailleurs. Les anciennes listes de rôles et de postes
        // étaient comparées par sous-chaînes au nom d'utilisateur et à l'intitulé du poste, et
        // ne lisaient que les permissions attribuées en direct au compte.
        // Un circuit qui désigne ses lanceurs fait foi : le moteur de droits a déjà donné ou retiré
        // le droit de créer selon la désignation.
        Permissions exigee = def.getLanceurs().isEmpty() ? def.getPermissionInitiatrice()
                : com.sodepa.erp.workflow.application.lanceurs.DroitsDeCreation.pour(def.getEntite())
                        .orElse(def.getPermissionInitiatrice());
        if (exigee != null && !aLaPermission(userData, exigee)) {
            throw new AccesRefuseException("Initier le circuit [" + workflowCode + "] exige la permission "
                    + exigee.name() + ".");
        }
    }

    /**
     * Teste si un utilisateur peut initier un workflow sans lever d'exception.
     */
    @Transactional(readOnly = true)
    public boolean canInitiateWorkflow(String workflowCode) {
        try {
            verifierEligibiliteMaker(workflowCode);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Récupère la liste de toutes les opérations métiers configurées dans le système.
     */
    @Transactional(readOnly = true)
    public List<WorkflowMetierResponse> listerMetiers() {
        utilsService.hasPermission(Permissions.WORKFLOW_CONFIG);
        return workflowMetierRepository.findAll().stream()
                .map(this::mapToMetierResponse)
                .collect(Collectors.toList());
    }

    /**
     * Récupère la liste de toutes les opérations métiers configurées dans le système.
     */
    @Transactional(readOnly = true)
    public Page<WorkflowMetierResponse> listerActiveMetiers(Pageable pageable) {
        utilsService.hasPermission(Permissions.WORKFLOW_CONFIG);
        Page<WorkflowMetierEntity> page = workflowMetierRepository.findAllByIsActiveTrue(pageable);
        return new PageImpl<>(
                page.getContent().stream().map(this::mapToMetierResponse).collect(Collectors.toList()),
                pageable,
                page.getTotalElements()
        );
    }


    /**
     * Tous les circuits, pour le studio. Le filtre « circuits dont un de mes postes
     * est acteur » ne servait qu'à défaut d'administrateur ({@code isAdmin()}
     * répond toujours non) : le studio ne voyait que les circuits où l'on
     * intervient. La configuration voit tout ; les autres n'ont pas cette liste.
     */
    @Transactional(readOnly = true)
    public Page<WorkflowDefinitionResponse> listerPageDefinitions(Pageable pageable, Boolean active) {
        return listerPageDefinitions(pageable, active, null, null, true);
    }

    /**
     * Circuits, page par page, filtrés par la base. Les anciennes versions n'y
     * figurent qu'à la demande ({@code avecArchives}) : elles ne se modifient
     * plus et encombreraient la liste.
     *
     * @param actif     état du circuit ; absent = tous
     * @param domaine   domaine ; absent = tous
     * @param recherche intitulé, code, description, opération métier ou unité
     */
    @Transactional(readOnly = true)
    public Page<WorkflowDefinitionResponse> listerPageDefinitions(Pageable pageable, Boolean actif, WorkflowDomaine domaine,
                                                                  String recherche, boolean avecArchives) {
        return listerPageDefinitions(pageable, actif, domaine, null, recherche, avecArchives);
    }

    /** Circuits, page par page ; {@code entite} filtre sur ce que porte le circuit (absent = tous). */
    @Transactional(readOnly = true)
    public Page<WorkflowDefinitionResponse> listerPageDefinitions(Pageable pageable, Boolean actif, WorkflowDomaine domaine,
                                                                  String entite, String recherche, boolean avecArchives) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_LIRE);
        String entiteNormalisee = entite != null && !entite.isBlank() ? com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.normaliser(entite) : null;
        Page<WorkflowDefinitionEntity> page = workflowDefinitionRepository.rechercher(avecArchives, actif == null,
                Boolean.TRUE.equals(actif), domaine == null, domaine != null ? domaine : WorkflowDomaine.GOUVERNANCE,
                entiteNormalisee == null, entiteNormalisee != null ? entiteNormalisee : "",
                motifRecherche(recherche), pageable);
        List<UUID> ids = page.getContent().stream().map(WorkflowDefinitionEntity::getId).toList();
        Map<UUID, Long> ouvertes = instancesOuvertesParCircuit(ids);
        Map<UUID, com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.DemandeEnAttente> enAttente = demandesEnAttente(ids);
        return page.map(def -> {
            WorkflowDefinitionResponse dto = mapToDefinitionResponse(def, enAttente);
            dto.setNombreInstancesOuvertes(ouvertes.getOrDefault(def.getId(), 0L));
            return dto;
        });
    }

    /** Un circuit, avec ses étapes, ses valideurs et le nombre de ses dossiers ouverts. */
    @Transactional(readOnly = true)
    public WorkflowDefinitionResponse getDefinition(UUID id) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_LIRE);
        WorkflowDefinitionEntity def = workflowDefinitionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Circuit introuvable : " + id));
        return getDefinitionSansControle(def);
    }

    /** Compteurs de l'écran des circuits, hors anciennes versions. */
    @Transactional(readOnly = true)
    public SyntheseCircuitsResponse getSyntheseDefinitions() {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_LIRE);
        long actifs = 0;
        long inactifs = 0;
        for (Object[] ligne : workflowDefinitionRepository.compterParEtat()) {
            long nombre = ((Number) ligne[1]).longValue();
            if (Boolean.TRUE.equals(ligne[0])) {
                actifs += nombre;
            } else {
                inactifs += nombre;
            }
        }
        return new SyntheseCircuitsResponse(actifs + inactifs, actifs, inactifs);
    }

    private Map<UUID, Long> instancesOuvertesParCircuit(List<UUID> definitions) {
        if (definitions.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> ouvertes = new HashMap<>();
        for (Object[] ligne : workflowInstanceRepository.compterOuvertesParCircuit(definitions)) {
            ouvertes.put((UUID) ligne[0], ((Number) ligne[1]).longValue());
        }
        return ouvertes;
    }

    private static final String ARCHIVE_NE_CHANGE_PAS_DE_STATUT =
            "Cette ancienne version du circuit ne se remet pas en service : activez sa version courante.";
    private static final String ARCHIVE_NE_SE_MODIFIE_PAS = "Cette ancienne version du circuit ne se modifie plus.";

    /**
     * Active ou désactive un circuit. Désactivé, il ne reçoit plus de nouvelles
     * demandes ; ses dossiers en cours vont à leur terme.
     * <p>Depuis un écran, la mise en service et la mise hors service partent en
     * validation : les règles de mise en service sont vérifiées dès la demande,
     * puis de nouveau à l'approbation.</p>
     */
    @Transactional
    public WorkflowDefinitionResponse changerStatutDefinition(UUID id, boolean actif) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_ACTIVER);
        WorkflowDefinitionEntity def = circuitCourant(id, ARCHIVE_NE_CHANGE_PAS_DE_STATUT);
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = gouvernanceSiDemandeEcran();
        if (gouvernance == null) {
            return appliquerStatut(def, actif);
        }
        exigerAucuneDemande(def);
        if (def.isActif() == actif) {
            return getDefinitionSansControle(def);
        }
        if (actif) {
            verifierMiseEnService(def);
            return gouvernance.mettreEnService(def.getId(), def.getVersion());
        }
        return gouvernance.mettreHorsService(def.getId(), def.getVersion());
    }

    /**
     * Applique la mise en service ou hors service approuvée, sur la version du
     * circuit vue à la demande. Appelée par le moteur, au nom de l'auteur.
     */
    @Transactional
    public WorkflowDefinitionResponse appliquerStatutDefinition(UUID id, Integer version, boolean actif) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_ACTIVER);
        WorkflowDefinitionEntity def = circuitCourant(id, ARCHIVE_NE_CHANGE_PAS_DE_STATUT);
        exigerVersion(def, version);
        return appliquerStatut(def, actif);
    }

    private WorkflowDefinitionResponse appliquerStatut(WorkflowDefinitionEntity def, boolean actif) {
        if (actif && !def.isActif()) {
            verifierMiseEnService(def);
            def.setEntiteFigee(true);
        }
        def.setActif(actif);
        def = workflowDefinitionRepository.save(def);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(def.getId())
                .actionType("STATUT_DEFINITION")
                .commentaire("Circuit " + def.getCode() + (actif ? " activé" : " désactivé"))
                .timestamp(java.time.LocalDateTime.now())
                .build());
        return getDefinitionSansControle(def);
    }

    /** Règles qu'un circuit doit tenir pour entrer en service. */
    private void verifierMiseEnService(WorkflowDefinitionEntity def) {
        exigerEtapesDecidables(def);
        exigerSeulActif(def);
        controleDerniereEtape.verifier(def);
        reglesEntite.verifierEtapes(def);
        verifierLanceurs(def, true);
    }

    /** @param entreEnService les droits des personnes désignées vont changer */
    private void verifierLanceurs(WorkflowDefinitionEntity def, boolean entreEnService) {
        if (def.getLanceurs().isEmpty()) {
            return;
        }
        reglesLanceurs.verifier(def);
        if (entreEnService) {
            reglesLanceurs.verifierMiseEnService(def);
        }
    }

    /** Porte les lanceurs d'un circuit sur sa copie ou sa nouvelle version. */
    private static void copierLanceurs(WorkflowDefinitionEntity source, WorkflowDefinitionEntity cible) {
        source.getLanceurs().forEach(l -> cible.getLanceurs().add(l.copiePour(cible)));
    }

    /** Version courante du circuit ; une ancienne version est refusée avec ce message. */
    private WorkflowDefinitionEntity circuitCourant(UUID id, String siArchive) {
        WorkflowDefinitionEntity def = workflowDefinitionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Circuit introuvable : " + id));
        if (def.estArchive()) {
            throw new ConflitMetierException("CIRCUIT_ARCHIVE", siArchive);
        }
        return def;
    }

    /**
     * Gouvernance des circuits, quand l'action vient d'un écran : elle part
     * alors en validation. Absente (moteur qui applique une décision,
     * traitement automatique, contexte sans gouvernance), l'action s'applique.
     */
    private com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernanceSiDemandeEcran() {
        if (gouvernanceCircuits == null
                || !com.sodepa.erp.workflow.application.operations.CircuitDesOperations.partEnValidation()) {
            return null;
        }
        return gouvernanceCircuits.getIfAvailable();
    }

    private Map<UUID, com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.DemandeEnAttente> demandesEnAttente(List<UUID> circuits) {
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = gouvernanceCircuits == null ? null : gouvernanceCircuits.getIfAvailable();
        return gouvernance == null ? Map.of() : gouvernance.demandesEnAttente(circuits);
    }

    /** Tant qu'une demande attend sur le circuit, il ne change pas : ni modification, ni autre demande. */
    private void exigerAucuneDemande(WorkflowDefinitionEntity def) {
        demandesEnAttente(List.of(def.getId())).values().stream().findFirst().ifPresent(d -> {
            throw new ConflitMetierException("CIRCUIT_DEMANDE_EN_ATTENTE", String.format(
                    "La demande « %s » attend sa validation sur ce circuit : il ne change pas avant la décision.",
                    libelleOperation(d.operation())));
        });
    }

    /** La demande approuvée porte sur la version vue à la demande, pas sur une autre. */
    private static void exigerVersion(WorkflowDefinitionEntity def, Integer version) {
        if (version != null && !version.equals(def.getVersion())) {
            throw new ConflitMetierException("CIRCUIT_MODIFIE_DEPUIS_LA_DEMANDE", String.format(
                    "Le circuit a changé depuis la demande (version %d, demande faite sur la version %d) : "
                            + "elle ne peut qu'être rejetée.", def.getVersion(), version));
        }
    }

    private <T> T dansUneTransactionSeparee(java.util.function.Supplier<T> action) {
        TransactionTemplate separee = new TransactionTemplate(transactionManager);
        separee.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return separee.execute(s -> action.get());
    }

    /**
     * Copie de travail d'un circuit, jamais enregistrée : les changements
     * demandés s'y essaient, pour vérifier dès la demande les règles que
     * l'approbation vérifiera. Mêmes identifiants que l'original.
     */
    private WorkflowDefinitionEntity copieDeTravail(WorkflowDefinitionEntity def) {
        WorkflowDefinitionEntity copie = WorkflowDefinitionEntity.builder()
                .id(def.getId())
                .code(def.getCode())
                .intitule(def.getIntitule())
                .description(def.getDescription())
                .domaine(def.getDomaine())
                .entite(def.getEntite())
                .operation(def.getOperation())
                .entiteFigee(def.isEntiteFigee())
                .metier(def.getMetier())
                .uniteOrganisationnelle(def.getUniteOrganisationnelle())
                .permissionInitiatrice(def.getPermissionInitiatrice())
                .version(def.getVersion())
                .actif(def.isActif())
                .dateCreation(def.getDateCreation())
                .build();
        def.getEtapes().stream()
                .sorted(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(etape -> {
                    WorkflowEtapeDefinitionEntity c = copierEtape(etape, copie);
                    c.setId(etape.getId());
                    c.setCodeEtape(etape.getCodeEtape());
                    for (int i = 0; i < etape.getActeurs().size() && i < c.getActeurs().size(); i++) {
                        c.getActeurs().get(i).setId(etape.getActeurs().get(i).getId());
                    }
                    copie.getEtapes().add(c);
                });
        copierLanceurs(def, copie);
        copie.recalculerBornes();
        return copie;
    }

    /**
     * Copie un circuit, étapes et valideurs compris, en un nouveau brouillon :
     * nouveau code, version 1, désactivé. Le modèle n'est pas touché.
     *
     * @param intitule intitulé de la copie ; absent, celui du modèle suivi de « (copie) »
     */
    @Transactional
    public WorkflowDefinitionResponse dupliquerDefinition(UUID id, String intitule) {
        return dupliquerDefinition(id, intitule, null);
    }

    /**
     * Duplique un circuit : une création de circuit, qui part en validation
     * comme les autres, hors l'administrateur système tant qu'aucun circuit
     * dédié n'est en service.
     *
     * @param motifDoublon pourquoi maintenir la copie malgré un circuit ressemblant
     */
    @Transactional
    public WorkflowDefinitionResponse dupliquerDefinition(UUID id, String intitule, String motifDoublon) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_DUPLIQUER);
        var duplication = new com.sodepa.erp.workflow.application.gouvernance.DuplicationCircuit(id, intitule, motifDoublon);
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits ecran = gouvernanceSiDemandeEcran();
        if (ecran != null && !creationHorsValidation()) {
            return ecran.dupliquer(duplication);
        }
        if (ecran != null) {
            creationsSousCircuit.getObject().exiger(
                    com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.TYPE, duplication);
        }
        return appliquerDuplication(id, intitule);
    }

    /** Duplication appliquée : par l'administrateur système, ou à l'approbation de sa demande. */
    @Transactional
    public WorkflowDefinitionResponse appliquerDuplication(UUID id, String intitule) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_DUPLIQUER);
        WorkflowDefinitionEntity modele = workflowDefinitionRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Circuit introuvable : " + id));
        String titre = (intitule != null && !intitule.isBlank()) ? intitule.trim() : modele.getIntitule() + " (copie)";
        String code = nouveauCodeCircuit();
        WorkflowDefinitionEntity copie = WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .intitule(titre.length() > 150 ? titre.substring(0, 150) : titre)
                .description(modele.getDescription())
                .domaine(modele.getDomaine())
                .entite(modele.getEntite())
                .operation(modele.getOperation())
                .entiteFigee(false)
                .metier(modele.getMetier())
                .uniteOrganisationnelle(modele.getUniteOrganisationnelle())
                .permissionInitiatrice(modele.getPermissionInitiatrice())
                .version(1)
                .actif(false)
                .dateCreation(Instant.now())
                .build();
        modele.getEtapes().stream()
                .sorted(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(etape -> copie.getEtapes().add(copierEtape(etape, copie)));
        copierLanceurs(modele, copie);
        copie.recalculerBornes();
        WorkflowDefinitionEntity enregistree = workflowDefinitionRepository.save(copie);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(enregistree.getId())
                .actionType("DUPLICATION_DEFINITION")
                .commentaire("Circuit " + enregistree.getCode() + " copié de " + modele.getCode())
                .timestamp(java.time.LocalDateTime.now())
                .build());
        return getDefinitionSansControle(enregistree);
    }

    private static WorkflowEtapeDefinitionEntity copierEtape(WorkflowEtapeDefinitionEntity source, WorkflowDefinitionEntity circuit) {
        WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(circuit)
                .ordre(source.getOrdre())
                .codeEtape(circuit.getCode() + "-E" + source.getOrdre())
                .entityPackageReference(source.getEntityPackageReference())
                .intitule(source.getIntitule())
                .description(source.getDescription())
                .typeEtape(source.getTypeEtape())
                .modeActionValidation(source.getModeActionValidation())
                .autoriserAjoutFichier(source.getAutoriserAjoutFichier())
                .fichierValidationObligatoire(source.getFichierValidationObligatoire())
                .politiqueValidation(source.getPolitiqueValidation())
                .strategieAssignation(source.getStrategieAssignation())
                .valeurAssignation(source.getValeurAssignation())
                .delaiSlaHeures(source.getDelaiSlaHeures())
                .actionDepassementSla(source.getActionDepassementSla())
                .entiteACreer(source.getEntiteACreer())
                .champsCreationObligatoires(source.getChampsCreationObligatoires() != null
                        ? new ArrayList<>(source.getChampsCreationObligatoires()) : null)
                .champsCreationSaisis(source.getChampsCreationSaisis() != null
                        ? new ArrayList<>(source.getChampsCreationSaisis()) : null)
                .actif(source.isActif())
                .build();
        for (WorkflowEtapeActeurDefinitionEntity acteur : source.getActeurs()) {
            etape.getActeurs().add(WorkflowEtapeActeurDefinitionEntity.builder()
                    .id(UUID.randomUUID())
                    .etapeDefinition(etape)
                    .intituleAction(acteur.getIntituleAction())
                    .employe(acteur.getEmploye())
                    .utilisateur(acteur.getUtilisateur())
                    .uniteOrganisationnelle(acteur.getUniteOrganisationnelle())
                    .poste(acteur.getPoste())
                    .strategieAssignation(acteur.getStrategieAssignation())
                    .modeActionValidation(acteur.getModeActionValidation())
                    .donnees(acteur.getDonnees() != null ? new LinkedHashMap<>(acteur.getDonnees()) : null)
                    .valeurAssignation(acteur.getValeurAssignation())
                    .obligatoire(acteur.isObligatoire())
                    .canBeDelegate(acteur.isCanBeDelegate())
                    .delaiSlaHeures(acteur.getDelaiSlaHeures())
                    .actionDepassementSla(acteur.getActionDepassementSla())
                    .actif(acteur.isActif())
                    .build());
        }
        return etape;
    }

    /**
     * Lance une instance d'essai du circuit, actif ou brouillon, sans objet
     * métier : ses tâches arrivent chez les valideurs réels, qui décident comme
     * pour un vrai dossier, et elle se clôt sans rien appliquer. Révèle avant
     * la mise en service une étape dont personne ne peut décider.
     */
    @Transactional
    public WorkflowInstanceResponse demarrerEssai(UUID definitionId) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_TESTER);
        WorkflowDefinitionEntity def = workflowDefinitionRepository.findById(definitionId)
                .orElseThrow(() -> new RessourceIntrouvableException("Circuit introuvable : " + definitionId));
        if (def.estArchive()) {
            throw new ConflitMetierException("CIRCUIT_ARCHIVE", "Cette ancienne version du circuit ne se teste plus.");
        }
        exigerEtapesDecidables(def);
        UserData userData = utilsService.getCurrentUserData();
        UUID moi = UUID.fromString(userData.userId());
        Map<String, Object> contexte = new LinkedHashMap<>();
        contexte.put("essai", true);
        contexte.put("circuit", def.getCodeCircuit());
        contexte.put("lancePar", userData.username());
        WorkflowInstanceEntity instance = demarrerSurCircuit(def, userRepository.findById(moi).orElse(null), moi,
                WorkflowInstanceRepository.ENTITE_ESSAI, UUID.randomUUID().toString(), contexte, null, null);
        return mapToInstanceResponse(instance);
    }

    /** Une instance d'essai ne porte aucun objet métier. */
    public static boolean estEssai(WorkflowInstanceEntity instance) {
        return WorkflowInstanceRepository.ENTITE_ESSAI.equals(instance.getEntityName());
    }

    /**
     * Chaque étape active d'un circuit en service doit pouvoir produire une
     * tâche : sans valideur actif, le dossier s'y arrêterait sans que personne
     * ne le voie.
     */
    private void exigerEtapesDecidables(WorkflowDefinitionEntity def) {
        List<WorkflowEtapeDefinitionEntity> actives = def.getEtapes().stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .toList();
        if (actives.isEmpty()) {
            throw new ConflitMetierException("CIRCUIT_SANS_ETAPE", "Ajoutez au moins une étape active à ce circuit.");
        }
        List<String> sansValideur = actives.stream()
                .filter(e -> e.getActeurs() == null
                        || e.getActeurs().stream().noneMatch(WorkflowEtapeActeurDefinitionEntity::isActif))
                .map(WorkflowEtapeDefinitionEntity::getIntitule)
                .toList();
        if (!sansValideur.isEmpty()) {
            throw new ConflitMetierException("ETAPE_SANS_VALIDEUR",
                    "Ces étapes n'ont aucun valideur actif : " + String.join(", ", sansValideur) + ".");
        }
    }

    /**
     * Une opération métier, pour une unité donnée, n'a qu'un circuit actif :
     * avec deux, le dossier suivrait l'un ou l'autre au hasard.
     */
    private void exigerSeulActif(WorkflowDefinitionEntity def) {
        exigerSeulActifSurEntite(def);
        exigerSeulActifSurOperation(def);
        if (def.getMetier() == null) {
            return;
        }
        UUID unite = def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null;
        workflowDefinitionRepository.findByMetierId(def.getMetier().getId()).stream()
                .filter(WorkflowDefinitionEntity::isActif)
                .filter(autre -> !autre.getId().equals(def.getId()))
                .filter(autre -> Objects.equals(unite,
                        autre.getUniteOrganisationnelle() != null ? autre.getUniteOrganisationnelle().getId() : null))
                .findFirst()
                .ifPresent(autre -> {
                    throw new ConflitMetierException("CIRCUIT_DEJA_ACTIF", String.format(
                            "Le circuit « %s » (%s) est déjà actif pour cette opération et cette unité : désactivez-le d'abord.",
                            autre.getIntitule(), autre.getCodeCircuit()));
                });
    }

    /**
     * Un type d'entité, pour une unité donnée, n'a qu'un circuit actif, plus un
     * commun à toutes les unités ; le circuit standard est seul de son espèce.
     * Les opérations métier et les documents GED en ont autant qu'il faut.
     */
    private void exigerSeulActifSurEntite(WorkflowDefinitionEntity def) {
        String entite = def.getEntite();
        if (entite == null || com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.OPERATION.equals(entite) || com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.DOCUMENT_GED.equals(entite)) {
            return;
        }
        boolean standard = com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.TOUS_TYPES.equals(entite);
        UUID unite = def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null;
        workflowDefinitionRepository.actifsSurEntite(entite).stream()
                .filter(autre -> !autre.getId().equals(def.getId()))
                .filter(autre -> standard || Objects.equals(unite,
                        autre.getUniteOrganisationnelle() != null ? autre.getUniteOrganisationnelle().getId() : null))
                .findFirst()
                .ifPresent(autre -> {
                    throw new ConflitMetierException("CIRCUIT_DEJA_ACTIF", String.format(
                            "Le circuit « %s » (%s) est déjà actif pour « %s »%s : désactivez-le d'abord.",
                            autre.getIntitule(), autre.getCodeCircuit(), catalogueEntites.libelle(entite),
                            standard ? "" : (unite == null ? " (toutes unités)" : " et cette unité")));
                });
    }

    /**
     * Une opération sous circuit, pour une unité donnée, n'a qu'un circuit
     * actif, plus un commun à toutes les unités.
     */
    private void exigerSeulActifSurOperation(WorkflowDefinitionEntity def) {
        if (def.getOperation() == null) {
            return;
        }
        UUID unite = def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null;
        workflowDefinitionRepository.actifsSurOperation(def.getOperation()).stream()
                .filter(autre -> !autre.getId().equals(def.getId()))
                .filter(autre -> Objects.equals(unite,
                        autre.getUniteOrganisationnelle() != null ? autre.getUniteOrganisationnelle().getId() : null))
                .findFirst()
                .ifPresent(autre -> {
                    throw new ConflitMetierException("CIRCUIT_DEJA_ACTIF", String.format(
                            "Le circuit « %s » (%s) valide déjà « %s »%s : désactivez-le d'abord.",
                            autre.getIntitule(), autre.getCodeCircuit(), libelleOperation(def.getOperation()),
                            unite == null ? " (toutes unités)" : " pour cette unité"));
                });
    }

    /**
     * Opération qu'un circuit peut valider : il porte sur OPERATION, et elle
     * est sous circuit. Vide : aucune.
     */
    private String operationValidee(String entite, String operation) {
        if (operation == null || operation.isBlank()) {
            return null;
        }
        String code = operation.trim();
        if (!com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.OPERATION.equals(entite)) {
            throw new ConflitMetierException("OPERATION_HORS_OPERATION",
                    "Seul un circuit qui porte sur une opération métier peut valider une opération.");
        }
        if (catalogueOperations != null && catalogueOperations.operation(code).isEmpty()) {
            throw new ConflitMetierException("OPERATION_INCONNUE", "Opération inconnue : " + code + ".");
        }
        return code;
    }

    private String libelleOperation(String code) {
        if (code == null) {
            return null;
        }
        return catalogueOperations == null ? code
                : catalogueOperations.operation(code).map(o -> o.regle().libelle()).orElse(code);
    }

    private WorkflowDefinitionResponse getDefinitionSansControle(WorkflowDefinitionEntity def) {
        WorkflowDefinitionResponse dto = mapToDefinitionResponse(def);
        dto.setNombreInstancesOuvertes(instancesOuvertesParCircuit(List.of(def.getId())).getOrDefault(def.getId(), 0L));
        return dto;
    }

    /** Prochain code libre de circuit ({@code WFD-…}). */
    private String nouveauCodeCircuit() {
        String prefixe = WorkflowDefinitionEntity.getPrefixeCode();
        long seq = CodeSequenceService.nextOrCount(codeSequenceService, "seq_code_workflow_def", workflowDefinitionRepository::count);
        String code = CodeGenerator.generate(prefixe, seq);
        while (workflowDefinitionRepository.existsByCode(code)) {
            seq++;
            code = CodeGenerator.generate(prefixe, seq);
        }
        return code;
    }

    /**
     * Démarre une instance de workflow via son code ou ID de définition (rétrocompatibilité).
     */
    @Transactional
    public WorkflowInstanceResponse demarrerWorkflow(DemarrerWorkflowRequest request) {
        WorkflowDefinitionEntity def;
        if (request.getWorkflowDefinitionId() != null) {
            def = workflowDefinitionRepository.findById(request.getWorkflowDefinitionId())
                    .orElseThrow(() -> new RessourceIntrouvableException("Définition introuvable avec l'ID: " + request.getWorkflowDefinitionId()));
        } else if (request.getWorkflowDefinitionCode() != null && !request.getWorkflowDefinitionCode().isBlank()) {
            def = workflowDefinitionRepository.findByCode(request.getWorkflowDefinitionCode())
                    .orElseThrow(() -> new RessourceIntrouvableException("Définition introuvable avec le code: " + request.getWorkflowDefinitionCode()));
        } else {
            throw new RequeteInvalideException("L'identifiant ou le code du circuit est obligatoire");
        }

        verifierEligibiliteMaker(def.getCode());

        UUID requestedInitiateurId = request.getInitiateurId();
        UUID currentUserId = utilsService != null ? utilsService.getCurrentUserIdOrNull() : null;
        boolean pourLeCompteDAutrui = false;
        if (currentUserId != null) {
            // Initier pour le compte d'un autre est une substitution : permission dédiée, et tracée.
            if (!aLaPermission(utilsService.getCurrentUserData(), Permissions.WORKFLOW_SUBSTITUTION)) {
                requestedInitiateurId = currentUserId;
            }
            pourLeCompteDAutrui = requestedInitiateurId != null && !currentUserId.equals(requestedInitiateurId);
        }
        final UUID effectiveInitiateurId = requestedInitiateurId;
        if (effectiveInitiateurId == null) {
            throw new RequeteInvalideException("L'identifiant de l'initiateur est obligatoire");
        }

        UtilisateurEntity initiateur = userRepository.findById(effectiveInitiateurId).orElse(null);
        EmployeEntity employeInitiateur;
        if (initiateur != null) {
            employeInitiateur = employeRepository.findByUtilisateurId(initiateur.getId()).orElse(null);
        } else {
            employeInitiateur = employeRepository.findById(effectiveInitiateurId)
                    .orElseThrow(() -> new RessourceIntrouvableException("Initiateur introuvable: " + effectiveInitiateurId));
            initiateur = employeInitiateur.getUtilisateur();
            if (initiateur == null) {
                throw new ConflitMetierException("L'employé initiateur " + employeInitiateur.getMatricule() + " ne possède pas de compte utilisateur.");
            }
        }

        WorkflowEtapeDefinitionEntity premiereEtape = workflowEtapeRepository
                .findByWorkflowDefinitionIdOrderByOrdreAsc(def.getId()).stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .findFirst()
                .orElseThrow(() -> new ConflitMetierException("Le circuit ne possède aucune étape active"));

        Map<String, Object> initialPayload = workflowSnapshotMerger.combineInitialPayload(
                request.getContexte(), request.getInitialData());
        String contexteJson = initialPayload.isEmpty() ? null : workflowSnapshotMerger.toJson(initialPayload);

        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder()
                .id(UUID.randomUUID())
                .workflowDefinition(def)
                .entityName(request.getEntityName())
                .entityId(request.getEntityId())
                .initiateur(initiateur)
                .initiateurEmploye(employeInitiateur)
                .uniteOrganisationnelle(employeInitiateur != null ? employeInitiateur.getUniteOrganisationnelle() : def.getUniteOrganisationnelle())
                .statut(StatutWorkflowInstance.EN_COURS)
                .etapeCourante(premiereEtape)
                .donneesContexte(contexteJson)
                .dateInitiation(Instant.now())
                .build();

        instance = workflowInstanceRepository.save(instance);
        initierEtatWorkflow(instance, request.getOperationType(), initialPayload, initiateur, employeInitiateur);
        createNextStepTask(instance, premiereEtape);
        sendNotificationToNextStep(Collections.singleton(premiereEtape), instance);
        enregistrerAudit(instance, premiereEtape.getCodeEtape(), initiateur.getId(), ActionWorkflowAudit.INITIATION, null, "Initiation du circuit");
        if (pourLeCompteDAutrui) {
            tracerSubstitution(instance, premiereEtape.getCodeEtape(), currentUserId,
                    "Circuit initié pour le compte de " + initiateur.getUsername());
        }

        return mapToInstanceResponse(instance);
    }

    private boolean isRevisionTask(WorkflowTaskEntity tache) {
        return tache != null
                && tache.getIntituleAction() != null
                && tache.getIntituleAction().toLowerCase(Locale.ROOT).contains("révision");
    }

    /**
     * Traite une tâche de validation avec vérification d'assignation étanche (Verrou 1 anti-usurpation).
     */
    @Transactional
    public void traiterTache(TraitTaskWorkflowRequest request) {
        // Reprendre un dossier renvoyé en révision est aussi une décision : même permission que la route.
        utilsService.hasPermission(Permissions.WORKFLOW_DECISION);
        UserData userData = utilsService.getCurrentUserData();
        WorkflowTaskEntity tache = workflowTacheRepository.findById(request.getWorkflowTaskId()).orElse(null);
        if (tache == null) {
            throw new RessourceIntrouvableException("La tâche de workflow spécifiée est introuvable : " + request.getWorkflowTaskId());
        }

        if (tache.getStatut() != StatutWorkflowTache.PENDING) {
            throw new ConflitMetierException("Cette tâche a déjà été traitée ou n'est plus active (statut: " + tache.getStatut() + ").");
        }
        StatutWorkflowInstance statutDossier = tache.getWorkflowInstance() != null ? tache.getWorkflowInstance().getStatut() : null;
        // La révision suspend aussi le dossier : seule la tâche de correction de l'initiateur y reste ouverte.
        if (statutDossier == StatutWorkflowInstance.SUSPENDU && !isRevisionTask(tache)) {
            throw new ConflitMetierException("INSTANCE_SUSPENDUE",
                    "Ce dossier est suspendu : aucune décision n'y est prise avant sa reprise.");
        }
        boolean enRevision = statutDossier == StatutWorkflowInstance.SUSPENDU && isRevisionTask(tache);
        if (statutDossier != null && statutDossier != StatutWorkflowInstance.EN_COURS && !enRevision) {
            throw new ConflitMetierException("INSTANCE_CLOSE",
                    "Ce dossier n'est plus en cours (" + statutDossier + ") : il ne reçoit plus de décision.");
        }

        if (request.getDecision() == null || request.getDecision() == WorkflowDecision.PENDING) {
            throw new RequeteInvalideException("Une décision explicite (APPROUVED, REJETE, ou ASK_REVISION) est requise pour traiter une tâche.");
        }
        if ((request.getDecision() == WorkflowDecision.REJETE || request.getDecision() == WorkflowDecision.ASK_REVISION)
                && (request.getCommentaire() == null || request.getCommentaire().isBlank())) {
            throw new RequeteInvalideException("Un motif ou commentaire justificatif est obligatoire en cas de rejet ou de demande de révision.");
        }
        if (tache.getEtapeDefinition() == null) {
            throw new RessourceIntrouvableException("Définition d'étape introuvable pour cette tâche.");
        }
        if (!tache.getEtapeDefinition().isActif()) {
            throw new ConflitMetierException("L'étape de workflow associée à cette tâche n'est plus active.");
        }

        UUID connectedUserId = UUID.fromString(userData.userId());
        EmployeEntity empActeur = employeRepository.findByUtilisateurId(connectedUserId).orElse(null);

        // 1. Contrôle selon la typologie de l'étape
        switch (tache.getEtapeDefinition().getTypeEtape()) {
            case VALIDATION_HUMAINE -> processHumanValidation(tache, request, userData, empActeur);
            case CONTROLE_AUTO -> {
                // Le moteur ne sait rien contrôler seul : la personne désignée en répond.
                processHumanValidation(tache, request, userData, empActeur);
                processAutoValidation(tache, request);
            }
            case SIGNATURE_ELECTRONIQUE -> {
                processHumanValidation(tache, request, userData, empActeur);
                processElectronicSign(tache, request, userData);
            }
            default -> throw new IllegalStateException("WORKFLOW_STEP_TYPE_NOT_SUPPORTED");
        }

        WorkflowInstanceEntity instance = tache.getWorkflowInstance();

        // 2. Téléversement MinIO ou rattachement direct de fichier
        String uploadedFileUrl = null;
        boolean fileAllowed = ChampsModifiables.fichierPermis(tache.getModeActionValidation());
        boolean fieldsAllowed = ChampsModifiables.champsPermis(tache.getModeActionValidation());

        if (!fieldsAllowed) {
            request.setChampsModifiesJson(null);
        }
        exigerChampsAutorises(tache, request.getChampsModifiesJson());
        if (request.getDecision() == WorkflowDecision.APPROUVED && fieldsAllowed) {
            ChampsModifiables.exigerConformes(champsDeLaTache(tache,
                    workflowStateService.getLatestMergedDataMap(tache.getWorkflowInstance())),
                    request.getChampsModifiesJson());
        }
        Map<String, Object> champsSaisis = request.getChampsModifiesJson();

        if (request.getFile() != null && !request.getFile().isEmpty() && fileAllowed) {
            try {
                String safeEtapeCode = (tache.getEtapeDefinition().getCodeEtape() != null
                        ? tache.getEtapeDefinition().getCodeEtape() : "ETAPE").replaceAll("[^a-zA-Z0-9._-]", "_");
                String rawJustifName = request.getFile().getOriginalFilename() != null
                        ? request.getFile().getOriginalFilename() : "justificatif.pdf";
                String safeJustifName = java.nio.file.Paths.get(rawJustifName.replace("\\", "/")).getFileName().toString()
                        .replaceAll("[^a-zA-Z0-9._-]", "_");
                String subFolder = "workflows/" + instance.getId() + "/etapes/" + safeEtapeCode;
                String fileName = "justif_" + System.currentTimeMillis() + "_" + safeJustifName;
                uploadedFileUrl = minioService.uploadFile(request.getFile(), subFolder + "/" + fileName);
                ensureCurrentData(tache).put("fileUrl", uploadedFileUrl);
            } catch (Exception e) {
                log.error("Échec de l'upload vers MinIO pour la tâche {}: {}", tache.getId(), e.getMessage());
                throw new RuntimeException("Erreur de téléversement MinIO: " + e.getMessage(), e);
            }
        }

        if (request.getChampsModifiesJson() != null && !request.getChampsModifiesJson().isEmpty() && fieldsAllowed) {
            ensureCurrentData(tache).put(tache.getId().toString(), convertToString(request.getChampsModifiesJson()));
        }

        // 3. Contrôle de conformité de l'action requise par le validateur à cette étape
        if (request.getDecision() == WorkflowDecision.APPROUVED
                && tache.getModeActionValidation() != null
                && tache.getModeActionValidation() != ValidationStepActionMode.DO_NOTHING) {
            ValidationStepActionMode mode = tache.getModeActionValidation();
            boolean provideFile = request.getFile() != null && !request.getFile().isEmpty();
            boolean provideFields = champsSaisis != null && !champsSaisis.isEmpty();

            boolean mustProvideFile = (mode == ValidationStepActionMode.ADD_FILE || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE);
            boolean mustProvideFields = (mode == ValidationStepActionMode.SET_ATTRIBUTE || mode == ValidationStepActionMode.FILE_AND_ATTRIBUTE);

            if (mustProvideFile && !provideFile) {
                throw new RequeteInvalideException("Action requise non satisfaite : L'étape '" + tache.getEtapeDefinition().getIntitule() + "' impose obligatoirement l'ajout d'une pièce justificative.");
            }
            if (mustProvideFields && !provideFields) {
                throw new RequeteInvalideException("Action requise non satisfaite : L'étape '" + tache.getEtapeDefinition().getIntitule() + "' impose obligatoirement la modification de champs autorisés.");
            }
        }

        // 3 bis. Ce qui s'écrira à la fin du circuit : l'entité saisie à une étape de création, les corrections
        // de l'initiateur sur les entités en attente, les champs modifiés sur l'entité du circuit.
        if (request.getDecision() == WorkflowDecision.APPROUVED) {
            boolean tacheDeRevision = isRevisionTask(tache);
            String nomActeur = nomDuCompte(connectedUserId, userData.username());
            Map<String, org.springframework.web.multipart.MultipartFile> fichiersEntite =
                    request.getFichiersEntite() != null ? request.getFichiersEntite() : Map.of();
            if (!tacheDeRevision && tache.getEtapeDefinition().getEntiteACreer() != null) {
                operationsEnAttente.enregistrerCreation(tache, request.getEntiteACreer(), fichiersEntite,
                        connectedUserId, nomActeur);
            } else if (tacheDeRevision && (request.getCorrectionsEnAttente() != null || !fichiersEntite.isEmpty())) {
                operationsEnAttente.corriger(instance, request.getCorrectionsEnAttente(), fichiersEntite);
            }
            if (fieldsAllowed && !tacheDeRevision) {
                request.setChampsModifiesJson(operationsEnAttente.enregistrerModifications(tache,
                        request.getChampsModifiesJson(), connectedUserId, nomActeur));
            }
        }

        // 4. Enregistrement des mutations d'état sur la tâche
        tache.setDecision(request.getDecision());
        tache.setCommentaire(request.getCommentaire());
        tache.setDateDecision(Instant.now());
        if (request.getDecision() == WorkflowDecision.REJETE) {
            tache.setStatut(StatutWorkflowTache.REJETED);
        } else if (request.getDecision() == WorkflowDecision.ASK_REVISION) {
            tache.setStatut(StatutWorkflowTache.EXPIRED);
        } else {
            tache.setStatut(StatutWorkflowTache.APPROUVED);
        }
        workflowTacheRepository.save(tache);

        // 5. Fusion incrémentale de l'état dans ClickHouse (ou Outbox PostgreSQL) et déclenchement des Strategy Handlers
        if (request.getDecision() == WorkflowDecision.APPROUVED) {
            Map<String, Object> allowedPatch = fieldsAllowed ? request.getChampsModifiesJson() : null;
            String stateEventType = isRevisionTask(tache)
                    ? WorkflowStateService.EVENT_REVISION_PATCHED
                    : WorkflowStateService.EVENT_STEP_PATCHED;
            workflowStateService.recordStepDecision(
                    instance,
                    tache,
                    stateEventType,
                    allowedPatch,
                    uploadedFileUrl,
                    connectedUserId.toString(),
                    userData.username(),
                    resolveActorPoste(empActeur, tache),
                    request.getCommentaire()
            );
            workflowInstanceRepository.save(instance);

            String targetEntity = (tache.getEntityPackageReference() != null && !tache.getEntityPackageReference().isBlank())
                    ? tache.getEntityPackageReference()
                    : instance.getEntityName();
            for (WorkflowEntityHandler h : entityHandlerRegistry.getHandlers(targetEntity)) {
                h.onStepApproved(tache, champsSaisis);
            }

            // Publication de l'événement Spring pour tous les modules abonnés (EDA multi-modules)
            eventPublisher.publishEvent(new WorkflowStepApprovedEvent(
                    instance.getId(),
                    instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getCodeCircuit() : null,
                    instance.getEntityName(),
                    instance.getEntityId(),
                    tache.getEtapeDefinition().getCodeEtape(),
                    tache.getId(),
                    connectedUserId,
                    champsSaisis
            ));
        }

        // 6. Piste d'audit et ClickHouse
        ActionWorkflowAudit actionAudit = switch (request.getDecision()) {
            case APPROUVED -> ActionWorkflowAudit.APPROBATION;
            case REJETE -> ActionWorkflowAudit.REJET;
            case ASK_REVISION -> ActionWorkflowAudit.DEMANDE_REVISION;
            case PENDING -> throw new IllegalStateException("La décision PENDING ne peut pas être traitée dans l'audit");
        };

        enregistrerAudit(instance, tache.getEtapeDefinition().getCodeEtape(), connectedUserId, actionAudit, request.getDecision(), request.getCommentaire());
        MetriquesWorkflow.decision(codeCircuitDe(instance), actionAudit, tache.getDateCreation());

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .instanceId(instance.getId())
                .metierCode(instance.getWorkflowDefinition() != null && instance.getWorkflowDefinition().getMetier() != null ? instance.getWorkflowDefinition().getMetier().getCode() : null)
                .definitionId(instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getId() : null)
                .etapeId(tache.getEtapeDefinition().getId())
                .tacheId(tache.getId())
                .acteurId(tache.getEtapeActeur() != null ? tache.getEtapeActeur().getId() : null)
                .employeId(empActeur != null ? empActeur.getId() : (tache.getAssigneEmploye() != null ? tache.getAssigneEmploye().getId() : null))
                .matricule(empActeur != null ? empActeur.getMatricule() : (tache.getAssigneEmploye() != null ? tache.getAssigneEmploye().getMatricule() : null))
                .userId(connectedUserId.toString())
                .username(userData.username())
                .uniteId(instance.getUniteOrganisationnelle() != null ? instance.getUniteOrganisationnelle().getId() : null)
                .actionType("DECISION_TACHE")
                .decision(request.getDecision().name())
                .commentaire(request.getCommentaire())
                .timestamp(java.time.LocalDateTime.now())
                .payload(convertToString(mapToTacheResponse(tache)))
                .build());

        // 7. Traitement du cycle de vie selon la décision
        if (request.getDecision() == WorkflowDecision.REJETE) {
            if (tache.isObligatoire()) {
                cloturerInstanceRejetee(instance, tache.getEtapeDefinition(), connectedUserId, request.getCommentaire());
            } else {
                evaluerProgressionEtape(instance, tache.getEtapeDefinition(), connectedUserId, request.getCommentaire());
            }
        } else if (request.getDecision() == WorkflowDecision.ASK_REVISION) {
            instance.setStatut(StatutWorkflowInstance.SUSPENDU);
            workflowInstanceRepository.save(instance);

            creerTacheRevisionInitiateur(instance, tache.getEtapeDefinition(), request.getCommentaire());

            notificationService.notifierRejetDossierWorkflow(
                    instance.getInitiateur(),
                    instance.getInitiateurEmploye(),
                    tache.getEtapeDefinition().getCodeEtape(),
                    instance.getEntityName(),
                    instance.getEntityId(),
                    "Demande de révision / correction : " + request.getCommentaire()
            );

            eventPublisher.publishEvent(new WorkflowRevisionRequestedEvent(
                    instance.getId(),
                    instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getCodeCircuit() : null,
                    instance.getEntityName(),
                    instance.getEntityId(),
                    tache.getEtapeDefinition().getCodeEtape(),
                    connectedUserId,
                    request.getCommentaire()
            ));

            log.info("Workflow instance {} : Demande de révision formulée à l'étape {}, tâche assignée à l'initiateur",
                    instance.getId(), tache.getEtapeDefinition().getCodeEtape());
        } else if (request.getDecision() == WorkflowDecision.APPROUVED) {
            if (isRevisionTask(tache)) {
                // D5: L'initiateur a soumis ses corrections : réactivation du circuit et de l'étape courante
                instance.setStatut(StatutWorkflowInstance.EN_COURS);
                workflowInstanceRepository.save(instance);

                createNextStepTask(instance, tache.getEtapeDefinition());
                sendNotificationToNextStep(Collections.singleton(tache.getEtapeDefinition()), instance);

                log.info("Workflow instance {} : Corrections soumises par l'initiateur. Étape {} réactivée et notifiée aux validateurs.",
                        instance.getId(), tache.getEtapeDefinition().getCodeEtape());
            } else {
                evaluerProgressionEtape(instance, tache.getEtapeDefinition(), connectedUserId, request.getCommentaire());
            }
        }
    }

    private void processHumanValidation(WorkflowTaskEntity tache, TraitTaskWorkflowRequest request, UserData userData, EmployeEntity empActeur) {
        UUID connectedUserId = UUID.fromString(userData.userId());
        WorkflowInstanceEntity instance = tache.getWorkflowInstance();

        boolean isTacheRevision = isRevisionTask(tache);

        // Règle d'or Maker-Checker 4-yeux (D4) :
        // L'initiateur du dossier ne peut en aucun cas valider ou approuver une étape de son propre dossier,
        // même s'il est superviseur ou administrateur, sauf s'il s'agit expressément d'une tâche de révision/correction qui lui a été renvoyée.
        boolean isInitiateurUser = instance != null && instance.getInitiateur() != null && connectedUserId.equals(instance.getInitiateur().getId());
        boolean isInitiateurEmp = instance != null && instance.getInitiateurEmploye() != null && empActeur != null && empActeur.getId().equals(instance.getInitiateurEmploye().getId());
        if ((isInitiateurUser || isInitiateurEmp) && !isTacheRevision) {
            throw new AccesRefuseException("Ségrégation des tâches (principe Maker-Checker 4-yeux) : " +
                    "vous ne pouvez pas approuver ou valider une étape d'un dossier que vous avez vous-même initié.");
        }

        // 1. Le poste est prioritaire : décide celui qui l'occupe aujourd'hui, et lui seul.
        // La personne désignée au départ ne décide plus si elle a quitté le poste.
        // Une révision, elle, revient à l'auteur du dossier, pas à son poste.
        if (tache.getAssignePoste() != null && !isTacheRevision) {
            if (userData.posteData() != null && userData.posteData().stream()
                    .anyMatch(p -> tache.getAssignePoste().getId().toString().equals(p.id()))) {
                return;
            }
        } else {
            // 2. Sans poste, la personne désignée, par son compte ou son dossier d'employé
            if (tache.getAssigneUser() != null && tache.getAssigneUser().getId().equals(connectedUserId)) {
                return;
            }
            if (tache.getAssigneEmploye() != null && empActeur != null
                    && tache.getAssigneEmploye().getId().equals(empActeur.getId())) {
                return;
            }
        }

        // 4. Délégation active, reçue de celui à qui revient la tâche
        if (tache.isDelegated() || (tache.getEtapeActeur() != null && tache.getEtapeActeur().isCanBeDelegate())) {
            Instant now = Instant.now();
            boolean delegue = delegationPouvoirRepository.findByDelegataireIdAndStatut(connectedUserId, StatutDelegation.ACTIVE)
                    .stream()
                    .filter(del -> del.getDateDebut() != null && del.getDateFin() != null
                            && !now.isBefore(del.getDateDebut()) && !now.isAfter(del.getDateFin()))
                    .anyMatch(del -> del.getDelegant() != null && peutDeleguer(tache, del.getDelegant().getId()));
            if (delegue) {
                log.info("Accès validé par délégation active pour l'utilisateur {} sur la tâche {}",
                        userData.username(), tache.getId());
                return;
            }
        }

        // 5. Substitution : décider à la place de l'assigné. Ni la supervision ni la
        // configuration ne le permettent ; seule une permission dédiée, et l'acte est tracé.
        if (aLaPermission(userData, Permissions.WORKFLOW_SUBSTITUTION)) {
            tracerSubstitution(instance, tache.getEtapeDefinition() != null ? tache.getEtapeDefinition().getCodeEtape() : null,
                    connectedUserId, "Décision " + request.getDecision() + " prise à la place de " + assigneDe(tache));
            return;
        }

        throw new AccesRefuseException("Action interdite : vous n'êtes pas le validateur assigné à cette tâche ni son délégataire autorisé.");
    }

    /** Le délégant doit être celui à qui revient la tâche : l'occupant du poste, ou la personne désignée sans poste. */
    private boolean peutDeleguer(WorkflowTaskEntity tache, UUID delegantId) {
        if (tache.getAssignePoste() != null && !isRevisionTask(tache)) {
            return postesOccupes.titulaires(tache.getAssignePoste().getId()).stream()
                    .anyMatch(e -> e.getUtilisateur() != null && e.getUtilisateur().getId().equals(delegantId));
        }
        return tache.getAssigneUser() != null && tache.getAssigneUser().getId().equals(delegantId);
    }

    /**
     * Le valideur ne change que les champs métier du dossier, ou ceux que
     * l'étape ouvre si elle en fixe la liste : jamais un identifiant, un
     * statut ou une trace, sans quoi il approuverait autre chose que ce qui a
     * été demandé. Il ne peut pas non plus ajouter un champ absent du dossier.
     */
    private void exigerChampsAutorises(WorkflowTaskEntity tache, Map<String, Object> champs) {
        if (champs == null || champs.isEmpty()) {
            return;
        }
        Map<String, Object> listeEtape = isRevisionTask(tache) || tache.getEtapeActeur() == null
                ? null : tache.getEtapeActeur().getDonnees();
        boolean operation = tache.getWorkflowInstance() != null
                && MakerCheckerEntityName.OPERATION.name().equals(tache.getWorkflowInstance().getEntityName());
        Set<String> autorises = listeEtape != null && !listeEtape.isEmpty()
                ? listeEtape.keySet()
                : operation ? Set.of()
                : workflowStateService.getLatestMergedDataMap(tache.getWorkflowInstance()).keySet().stream()
                        .filter(WorkflowService::estChampMetier)
                        .collect(Collectors.toSet());
        List<String> refuses = champs.keySet().stream()
                .filter(k -> !autorises.contains(k) || !(listeEtape != null && !listeEtape.isEmpty()
                        ? ChampsModifiables.proposable(k, listeEtape.get(k)) : estChampMetier(k)))
                .sorted().toList();
        if (!refuses.isEmpty()) {
            throw new RequeteInvalideException("CHAMP_NON_MODIFIABLE",
                    "Cette étape ne permet pas de modifier : " + String.join(", ", refuses) + ".");
        }
    }

    /** Champs proposés au valideur de cette tâche, sur les données du dossier fournies. */
    private List<ChampModifiableResponse> champsDeLaTache(WorkflowTaskEntity tache, Map<String, Object> donneesDossier) {
        boolean operation = tache.getWorkflowInstance() != null
                && MakerCheckerEntityName.OPERATION.name().equals(tache.getWorkflowInstance().getEntityName());
        return ChampsModifiables.decrire(tache.getModeActionValidation(),
                tache.getEtapeActeur() != null ? tache.getEtapeActeur().getDonnees() : null,
                isRevisionTask(tache), operation, donneesDossier);
    }

    private static final Set<String> CHAMPS_TECHNIQUES = Set.of("id", "uuid", "statut", "status", "etat", "version",
            "datecreation", "datemodification", "createdat", "updatedat", "createdby", "updatedby", "decidedat",
            "datevalidation", "validepar", "creepar", "modifiepar", "actif", "supprime", "deleted");

    /** Champ métier : ni identifiant, ni statut, ni trace de création, de décision ou de circuit. */
    static boolean estChampMetier(String cle) {
        if (cle == null || cle.isBlank() || cle.startsWith("_")) {
            return false;
        }
        String k = cle.toLowerCase(Locale.ROOT).replace("_", "");
        return !CHAMPS_TECHNIQUES.contains(k)
                && !cle.endsWith("Id") && !cle.endsWith("Ids") && !cle.toLowerCase(Locale.ROOT).endsWith("_id")
                && !k.contains("uuid")
                && !k.startsWith("maker") && !k.startsWith("checker") && !k.startsWith("workflow");
    }

    private void processAutoValidation(WorkflowTaskEntity tache, TraitTaskWorkflowRequest request) {
        log.info("Traitement automatique SYSTEME de l'étape {}", tache.getEtapeDefinition().getCodeEtape());
        if (request.getDecision() == null) {
            request.setDecision(WorkflowDecision.APPROUVED);
        }
        if (request.getCommentaire() == null || request.getCommentaire().isBlank()) {
            request.setCommentaire("Contrôle automatique SYSTEME validé");
        }
    }

    private void processElectronicSign(WorkflowTaskEntity tache, TraitTaskWorkflowRequest request, UserData userData) {
        log.info("Application de la signature électronique pour la tâche {} par {}", tache.getId(), userData.username());
        String cachet = "Signature certifiée SODEPA - " + userData.username() + " [" + Instant.now() + "]";
        if (request.getCommentaire() == null || request.getCommentaire().isBlank()) {
            request.setCommentaire(cachet);
        } else {
            request.setCommentaire(request.getCommentaire() + " | " + cachet);
        }
    }

    private void creerTacheRevisionInitiateur(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etapeCourante, String motifRevision) {
        EmployeEntity initiateurEmp = instance.getInitiateurEmploye();
        if (initiateurEmp == null && instance.getInitiateur() != null) {
            initiateurEmp = employeRepository.findByUtilisateurId(instance.getInitiateur().getId()).orElse(null);
        }
        int delaiHeures = (etapeCourante.getDelaiSlaHeures() != null && etapeCourante.getDelaiSlaHeures() > 0)
                ? etapeCourante.getDelaiSlaHeures()
                : 48;
        Instant echeance = Instant.now().plus(delaiHeures, ChronoUnit.HOURS);

        // Expiration du cycle en cours (PENDING et éventuelles approbations/rejets antérieurs sur cette étape) avant nouvelle boucle
        List<WorkflowTaskEntity> tachesCycleCourant = workflowTacheRepository
                .findByWorkflowInstanceIdAndEtapeDefinitionId(instance.getId(), etapeCourante.getId())
                .stream()
                .filter(t -> t.getStatut() != StatutWorkflowTache.EXPIRED)
                .toList();

        for (WorkflowTaskEntity t : tachesCycleCourant) {
            t.setStatut(StatutWorkflowTache.EXPIRED);
            t.setCommentaire("Tâche clôturée : dossier renvoyé pour révision à l'initiateur.");
            workflowTacheRepository.save(t);
        }

        WorkflowTaskEntity tacheRevision = WorkflowTaskEntity.builder()
                .id(UUID.randomUUID())
                .workflowInstance(instance)
                .etapeDefinition(etapeCourante)
                .intituleAction("Révision / Correction suite aux réserves sur " + etapeCourante.getCodeEtape())
                .obligatoire(true)
                .assigneEmploye(initiateurEmp)
                .assigneUser(instance.getInitiateur())
                .statut(StatutWorkflowTache.PENDING)
                .modeActionValidation(ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)
                .commentaire("Motif de renvoi: " + motifRevision)
                .dateCreation(Instant.now())
                .dateEcheance(echeance)
                .isFirstTaskOfStep(true)
                .isLastTaskOfStep(false)
                .build();

        workflowTacheRepository.save(tacheRevision);

        enregistrerAudit(
                instance,
                etapeCourante.getCodeEtape(),
                instance.getInitiateur() != null ? instance.getInitiateur().getId() : null,
                ActionWorkflowAudit.DEMANDE_REVISION,
                WorkflowDecision.ASK_REVISION,
                "Demande de révision transmise à l'initiateur : " + motifRevision
        );
    }

    private String convertToString(Object o){
        try {
            return objectMapper.writeValueAsString(o);
        } catch (JsonProcessingException e) {
            log.error("Erreur de sérialisation JSON: {}", e.getMessage());
            throw new RuntimeException("Erreur de sérialisation JSON", e);
        }
    }

    private void sendNotificationToNextStep(Set<WorkflowEtapeDefinitionEntity> etapes, WorkflowInstanceEntity instance) {
        if (etapes == null || etapes.isEmpty()) return;

        Set<SendNotificationInput> notifInputs = new HashSet<>();
        for (WorkflowEtapeDefinitionEntity etape : etapes) {
            List<WorkflowTaskEntity> taches = workflowTacheRepository.findByWorkflowInstanceIdAndEtapeDefinitionId(instance.getId(), etape.getId());
            for (WorkflowTaskEntity t : taches) {
                UtilisateurEntity user = t.getAssigneUser();
                EmployeEntity emp = t.getAssigneEmploye();
                if (user != null) {
                    notifInputs.add(new SendNotificationInput(
                            "Nouvelle tâche à valider : " + etape.getIntitule(),
                            "Le dossier " + instance.getEntityName() + " [" + instance.getEntityId() + "] requiert votre validation à l'étape " + etape.getCodeEtape(),
                            emp != null ? emp.getTelephone() : null,
                            user.getEmail(),
                            user.getPrenom() + " " + user.getNom(),
                            user.getId(),
                            CanalNotification.EMAIL_ET_SMS,
                            instance.getId(),
                            etape.getCodeEtape()
                    ));
                }
            }
        }
        if (!notifInputs.isEmpty()) {
            notificationService.sendNotificationList(notifInputs);
        }
    }

    private void expirerTachesEnAttente(List<WorkflowTaskEntity> taches, String motif) {
        for (WorkflowTaskEntity t : taches) {
            if (t.getStatut() == StatutWorkflowTache.PENDING) {
                t.setStatut(StatutWorkflowTache.EXPIRED);
                t.setCommentaire(motif);
                workflowTacheRepository.save(t);
            }
        }
    }

    private void cloturerInstanceRejetee(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape, UUID acteurId, String commentaire) {
        instance.setStatut(StatutWorkflowInstance.REJETE);
        instance.setDateCloture(Instant.now());
        workflowInstanceRepository.save(instance);
        operationsEnAttente.abandonner(instance);

        expirerTachesEnAttente(
                workflowTacheRepository.findByWorkflowInstanceIdAndStatut(instance.getId(), StatutWorkflowTache.PENDING),
                "Tâche annulée suite au rejet définitif de l'instance : " + commentaire
        );

        log.info("Workflow instance {} REJETÉE à l'étape {}", instance.getId(), etape.getCodeEtape());

        DecisionDuMoteur.pendant(() -> eventPublisher.publishEvent(new WorkflowInstanceRejectedEvent(
                instance.getId(),
                instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getCodeCircuit() : null,
                instance.getEntityName(),
                instance.getEntityId(),
                etape.getCodeEtape(),
                acteurId,
                commentaire
        )));

        for (WorkflowEntityHandler h : entityHandlerRegistry.getHandlers(instance.getEntityName())) {
            try {
                h.onWorkflowRejected(instance, commentaire);
            } catch (Exception e) {
                log.error("Erreur dans le handler {} lors de onWorkflowRejected: {}", h.getClass().getSimpleName(), e.getMessage(), e);
            }
        }

        workflowStateService.recordTerminalEvent(
                instance,
                WorkflowStateService.EVENT_REJECTED,
                etape != null ? etape.getOrdre() : null,
                etape != null ? etape.getCodeEtape() : null,
                acteurId != null ? acteurId.toString() : null,
                resolveActorUsername(acteurId),
                resolveActorPoste(acteurId),
                commentaire
        );
        workflowInstanceRepository.save(instance);

        notificationService.notifierRejetDossierWorkflow(
                instance.getInitiateur(),
                instance.getInitiateurEmploye(),
                etape.getCodeEtape(),
                instance.getEntityName(),
                instance.getEntityId(),
                commentaire
        );
    }

    private void evaluerProgressionEtape(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etapeCourante, UUID dernierActeurId, String commentaire) {
        List<WorkflowTaskEntity> tachesEtape = workflowTacheRepository
                .findByWorkflowInstanceIdAndEtapeDefinitionId(instance.getId(), etapeCourante.getId());

        if (tachesEtape.isEmpty()) {
            return;
        }

        // D5: Exclure les anciennes tâches expirées/suspendues ainsi que la tâche de révision de l'initiateur
        List<WorkflowTaskEntity> tachesActives = tachesEtape.stream()
                .filter(t -> t.getStatut() != StatutWorkflowTache.EXPIRED)
                .filter(t -> !isRevisionTask(t))
                .collect(Collectors.toList());

        if (tachesActives.isEmpty()) {
            return;
        }

        List<WorkflowTaskEntity> tachesObligatoires = tachesActives.stream()
                .filter(WorkflowTaskEntity::isObligatoire)
                .collect(Collectors.toList());

        boolean toutesObligatoiresValidees = tachesObligatoires.stream()
                .allMatch(t -> t.getStatut() == StatutWorkflowTache.APPROUVED);

        List<WorkflowTaskEntity> tachesOptionnelles = tachesActives.stream()
                .filter(t -> !t.isObligatoire())
                .collect(Collectors.toList());

        boolean optionnelsSatisfaits = true;
        boolean peutEncoreAtteindreQuorum = true;
        if (!tachesOptionnelles.isEmpty()) {
            long approuveesOpt = tachesOptionnelles.stream().filter(t -> t.getStatut() == StatutWorkflowTache.APPROUVED).count();
            long pendingOpt = tachesOptionnelles.stream().filter(t -> t.getStatut() == StatutWorkflowTache.PENDING).count();
            long maxAtteignable = approuveesOpt + pendingOpt;
            PolitiqueValidation pol = etapeCourante.getPolitiqueValidation() != null
                    ? etapeCourante.getPolitiqueValidation()
                    : PolitiqueValidation.ONLY_ONE_CAN_VALIDATE;

            optionnelsSatisfaits = switch (pol) {
                case ONLY_ONE_CAN_VALIDATE -> approuveesOpt >= 1;
                case EVERY_BODY_CAN_VALIDATE -> approuveesOpt == tachesOptionnelles.size();
                case MUST_HAVE_MAJORITY -> approuveesOpt > (tachesOptionnelles.size() / 2);
            };
            peutEncoreAtteindreQuorum = switch (pol) {
                case ONLY_ONE_CAN_VALIDATE -> maxAtteignable >= 1;
                case EVERY_BODY_CAN_VALIDATE -> maxAtteignable == tachesOptionnelles.size();
                case MUST_HAVE_MAJORITY -> maxAtteignable > (tachesOptionnelles.size() / 2);
            };
        }

        if (!tachesOptionnelles.isEmpty() && !optionnelsSatisfaits && !peutEncoreAtteindreQuorum) {
            cloturerInstanceRejetee(instance, etapeCourante, dernierActeurId,
                    "Consensus / quorum devenu impossible à l'étape " + etapeCourante.getCodeEtape()
                            + (commentaire != null ? " : " + commentaire : ""));
            return;
        }

        if (!toutesObligatoiresValidees) {
            log.info("Étape {} : En attente de validation des acteurs obligatoires restants", etapeCourante.getCodeEtape());
            return;
        }

        if (optionnelsSatisfaits) {
            expirerTachesEnAttente(tachesEtape, "Étape franchie : condition de validation atteinte");
            nextStep(instance, etapeCourante, dernierActeurId, commentaire);
        }
    }

    /**
     * Un objet sous maker-checker ne change que par sa demande : le circuit qui
     * aboutit doit porter une demande encore en attente. Sans quoi un circuit
     * lancé sans demande, ou dont la demande a déjà été tranchée ailleurs,
     * appliquerait ses propres données. Un rejet, lui, reste possible.
     */
    private void exigerDemandeDuCircuit(WorkflowInstanceEntity instance) {
        boolean sousDemande = typeDemande(instance.getEntityName()).isPresent()
                || entityHandlerRegistry.getHandlers(instance.getEntityName()).stream()
                        .anyMatch(h -> !(h instanceof com.sodepa.erp.workflow.application.handler.DefaultWorkflowEntityHandler));
        if (!sousDemande) {
            return;
        }
        boolean enAttente = makerCheckerRequestRepo.findByWorkflowInstanceId(instance.getId())
                .filter(d -> d.getStatus() == MakerCheckerStatus.PENDING)
                .isPresent();
        if (!enAttente) {
            throw new ConflitMetierException("CIRCUIT_SANS_DEMANDE",
                    "Ce circuit ne porte aucune demande en attente sur cet objet : il ne peut pas aboutir. Rejetez-le.");
        }
    }

    private static Optional<MakerCheckerEntityName> typeDemande(String entityName) {
        if (entityName == null) {
            return Optional.empty();
        }
        String nom = entityName.trim();
        return java.util.Arrays.stream(MakerCheckerEntityName.values())
                .filter(t -> t.name().equalsIgnoreCase(nom))
                .findFirst();
    }

    /**
     * Relance le circuit d'une demande restée en attente sans circuit actif.
     *
     * <p>Seule façon de démarrer un circuit depuis l'API. Rien de ce que
     * l'appelant envoie n'est appliqué : les données et l'auteur sont ceux de la
     * demande, et le circuit est celui que le serveur choisit pour elle.</p>
     */
    @Transactional
    public WorkflowInstanceResponse relancerCircuit(String entityName, String entityId) {
        utilsService.hasPermission(Permissions.WORKFLOW_CONFIG);
        MakerCheckerEntityName type = typeDemande(entityName)
                .orElseThrow(() -> new RequeteInvalideException("OBJET_SANS_DEMANDE",
                        "Aucun circuit ne se relance sur ce type d'objet : " + entityName + "."));
        Instant maintenant = Instant.now();
        MakerCheckerRequestEntity demande = makerCheckerRequestRepo
                .findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(entityId, type, MakerCheckerStatus.PENDING)
                .stream()
                .filter(d -> d.getExpiredAt() == null || d.getExpiredAt().isAfter(maintenant))
                .findFirst()
                .orElseThrow(() -> new ConflitMetierException("RELANCE_SANS_DEMANDE",
                        "Aucune demande en attente sur cet objet : il n'y a pas de circuit à relancer."));
        boolean circuitEnCours = demande.getWorkflowInstanceId() != null
                && workflowInstanceRepository.findById(demande.getWorkflowInstanceId())
                        .filter(i -> i.getDateCloture() == null)
                        .isPresent();
        if (circuitEnCours) {
            throw new ConflitMetierException("CIRCUIT_DEJA_EN_COURS", "Le circuit de cette demande est déjà en cours.");
        }
        UtilisateurEntity auteur = auteurDe(demande).orElseThrow(() -> new ConflitMetierException("AUTEUR_INCONNU",
                "L'auteur de cette demande est inconnu : son circuit ne peut pas être relancé."));

        // Le circuit est celui que la configuration attache au type, recrutement compris.
        WorkflowInstanceEntity instance = demarrerPourInitiateur(auteur, auteur.getId(), type.name(), entityId,
                demande.getPayload(), demande.getId(), demande.getCheckerOperationType(), null);
        demande.setWorkflowInstanceId(instance.getId());
        makerCheckerRequestRepo.save(demande);
        tracerSubstitution(instance, instance.getEtapeCourante().getCodeEtape(), utilsService.getCurrentUserIdOrNull(),
                "Circuit relancé pour la demande " + demande.getId() + " de " + auteur.getUsername());
        return mapToInstanceResponse(instance);
    }

    private Optional<UtilisateurEntity> auteurDe(MakerCheckerRequestEntity demande) {
        try {
            return userRepository.findById(UUID.fromString(demande.getMakerId()));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private void nextStep(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etapeCourante, UUID acteurId, String commentaire) {
        List<WorkflowEtapeDefinitionEntity> etapes = workflowEtapeRepository
                .findByWorkflowDefinitionIdOrderByOrdreAsc(instance.getWorkflowDefinition().getId());

        Optional<WorkflowEtapeDefinitionEntity> suivanteOpt = etapes.stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .filter(e -> e.getOrdre() > etapeCourante.getOrdre())
                .findFirst();

        if (suivanteOpt.isPresent()) {
            WorkflowEtapeDefinitionEntity suivante = suivanteOpt.get();
            instance.setEtapeCourante(suivante);
            workflowInstanceRepository.save(instance);

            createNextStepTask(instance, suivante);
            sendNotificationToNextStep(Collections.singleton(suivante), instance);
            avancerSiValideeDOffice(instance, suivante);
            log.info("Workflow instance {} avance à l'étape: {}", instance.getId(), suivante.getCodeEtape());
        } else {
            exigerDemandeDuCircuit(instance);
            instance.setStatut(StatutWorkflowInstance.APPROUVE);
            instance.setDateCloture(Instant.now());
            Map<String, Object> finalData = workflowStateService.getLatestMergedDataMap(instance);
            workflowInstanceRepository.save(instance);

            enregistrerAudit(instance, etapeCourante.getCodeEtape(), acteurId, ActionWorkflowAudit.CLOTURE, WorkflowDecision.APPROUVED, "Circuit approuvé dans sa totalité : " + (commentaire != null ? commentaire : ""));
            log.info("Workflow instance {} TOTALEMENT APPROUVÉE !", instance.getId());

            DecisionDuMoteur.pendant(() -> eventPublisher.publishEvent(new WorkflowInstanceCompletedEvent(
                    instance.getId(),
                    instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getCodeCircuit() : null,
                    instance.getEntityName(),
                    instance.getEntityId(),
                    etapeCourante.getCodeEtape(),
                    acteurId,
                    commentaire,
                    finalData
            )));

            for (WorkflowEntityHandler h : entityHandlerRegistry.getHandlers(instance.getEntityName())) {
                // Une erreur annule la décision : avalée, le circuit se disait approuvé sans rien appliquer.
                DecisionDuMoteur.pendant(() -> h.onWorkflowCompleted(instance, finalData));
            }
            // Après le module (l'entité du circuit existe alors) : entités saisies et champs modifiés, tout ou rien.
            DecisionDuMoteur.pendant(() -> operationsEnAttente.executer(instance, acteurId, estEssai(instance)));

            workflowStateService.recordTerminalEvent(
                    instance,
                    WorkflowStateService.EVENT_COMPLETED,
                    etapeCourante.getOrdre(),
                    etapeCourante.getCodeEtape(),
                    acteurId != null ? acteurId.toString() : null,
                    resolveActorUsername(acteurId),
                    resolveActorPoste(acteurId),
                    commentaire
            );
            workflowInstanceRepository.save(instance);
        }
    }

    /**
     * Permissions sans lesquelles un valideur ne pourrait pas décider l'étape :
     * traiter une tâche et, à la dernière, appliquer la décision sur l'objet.
     */
    private Set<Permissions> permissionsRequises(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape) {
        Set<Permissions> requises = java.util.EnumSet.of(Permissions.WORKFLOW_DECISION);
        boolean derniere = workflowEtapeRepository
                .findByWorkflowDefinitionIdOrderByOrdreAsc(instance.getWorkflowDefinition().getId()).stream()
                .noneMatch(e -> e.isActif() && e.getOrdre() > etape.getOrdre());
        if (derniere) {
            if (MakerCheckerEntityName.OPERATION.name().equals(instance.getEntityName())) {
                catalogueOperations.decisionPour(workflowSnapshotMerger.parseMap(instance.getDonneesContexte()))
                        .ifPresent(requises::add);
            } else {
                typeDemande(instance.getEntityName()).flatMap(PermissionsDeDecision::pour).ifPresent(requises::add);
            }
        }
        return requises;
    }

    /**
     * Génère en parallèle les tâches pour les acteurs actifs d'une étape en résolvant l'employé, le poste et l'utilisateur.
     */
    private void createNextStepTask(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape) {
        List<WorkflowEtapeActeurDefinitionEntity> acteurs = workflowEtapeActeurRepository.findByEtapeDefinitionId(etape.getId());
        if (acteurs.isEmpty() && etape.getActeurs() != null && !etape.getActeurs().isEmpty()) {
            acteurs = etape.getActeurs();
        }

        List<WorkflowEtapeActeurDefinitionEntity> acteursActifs = acteurs.stream()
                .filter(WorkflowEtapeActeurDefinitionEntity::isActif)
                .toList();

        if (!acteurs.isEmpty() && acteursActifs.isEmpty()) {
            throw new ConflitMetierException("Aucun acteur actif n'est configuré sur l'étape '" + etape.getIntitule() + "'.");
        }

        if (!acteursActifs.isEmpty()) {
            boolean isUniqueActeur = acteursActifs.size() == 1;
            Set<Permissions> requises = permissionsRequises(instance, etape);

            for (WorkflowEtapeActeurDefinitionEntity act : acteursActifs) {
                // D4 : l'auteur n'est jamais désigné, même à défaut d'un autre valideur
                Optional<DesignationValideur.Valideur> designe = designationValideur.designer(instance, act, requises);
                if (designe.isEmpty() && designationValideur.auteurAutoriteFinale(instance, act, requises)) {
                    validerDOffice(instance, etape, act);
                    continue;
                }
                DesignationValideur.Valideur valideur = designe
                        .orElseThrow(() -> new ConflitMetierException("VALIDEUR_INTROUVABLE", String.format(
                                "Personne ne peut valider l'étape « %s » : le poste prévu%s n'est occupé par aucun agent "
                                        + "habilité à décider, autre que l'auteur, et aucun supérieur ne le peut.",
                                etape.getIntitule(), posteLisible(act))));
                EmployeEntity assigneEmploye = valideur.employe();
                UtilisateurEntity assigneUser = valideur.compte();
                if (valideur.remplace() != null) {
                    enregistrerAudit(instance, etape.getCodeEtape(), assigneUser.getId(), ActionWorkflowAudit.SUBSTITUTION, null,
                            "Le poste " + valideur.remplace().getIntitule() + " ne peut pas valider ce dossier : la tâche remonte au poste "
                                    + valideur.poste().getIntitule());
                }

                Integer slaHeures = act.getDelaiSlaHeures() != null ? act.getDelaiSlaHeures() : etape.getDelaiSlaHeures();
                Instant echeance = (slaHeures != null && slaHeures > 0) ? Instant.now().plus(slaHeures, ChronoUnit.HOURS) : null;
                boolean obligatoire = isUniqueActeur || act.isObligatoire();
                ValidationStepActionMode modeAction = act.getModeActionValidation() != null
                        ? act.getModeActionValidation()
                        : (etape.getModeActionValidation() != null ? etape.getModeActionValidation() : ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE);
                WorkflowTaskEntity tache = WorkflowTaskEntity.builder()
                        .id(UUID.randomUUID())
                        .workflowInstance(instance)
                        .etapeDefinition(etape)
                        .etapeActeur(act)
                        .intituleAction(act.getIntituleAction())
                        .obligatoire(obligatoire)
                        .isDelegated(false)
                        .assigneAEmploye(assigneEmploye)
                        .assigneUser(assigneUser)
                        .assignePoste(valideur.poste())
                        .statut(StatutWorkflowTache.PENDING)
                        .dateCreation(Instant.now())
                        .decision(WorkflowDecision.PENDING)
                        .dateEcheance(echeance)
                        .isLastTaskOfStep(etape.isLastTaskOfStep())
                        .isFirstTaskOfStep(etape.isFirstTaskOfStep())
                        .currentData(new HashMap<>())
                        .entityPackageReference(etape.getEntityPackageReference())
                        .modeActionValidation(modeAction)
                        .build();

                workflowTacheRepository.save(tache);
            }
        }
    }

    /**
     * L'auteur est lui-même l'autorité finale de l'étape (le DG, qui n'a
     * personne au-dessus de lui) : le système la valide, et le note.
     */
    private void validerDOffice(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape,
                                WorkflowEtapeActeurDefinitionEntity act) {
        String motif = "Validée automatiquement par le système : l'auteur est l'autorité finale de cette étape.";
        workflowTacheRepository.save(WorkflowTaskEntity.builder()
                .id(UUID.randomUUID())
                .workflowInstance(instance)
                .etapeDefinition(etape)
                .etapeActeur(act)
                .intituleAction(act.getIntituleAction())
                .obligatoire(true)
                .assigneAEmploye(instance.getInitiateurEmploye())
                .assigneUser(instance.getInitiateur())
                .statut(StatutWorkflowTache.APPROUVED)
                .decision(WorkflowDecision.APPROUVED)
                .commentaire(motif)
                .dateCreation(Instant.now())
                .dateDecision(Instant.now())
                .isLastTaskOfStep(etape.isLastTaskOfStep())
                .isFirstTaskOfStep(etape.isFirstTaskOfStep())
                .currentData(new HashMap<>())
                .modeActionValidation(ValidationStepActionMode.DO_NOTHING)
                .build());
        enregistrerAudit(instance, etape.getCodeEtape(), DecisionDuMoteur.SYSTEME, ActionWorkflowAudit.APPROBATION,
                WorkflowDecision.APPROUVED, motif);
    }

    /** Une étape dont toutes les tâches ont été validées d'office passe d'elle-même à la suivante. */
    private void avancerSiValideeDOffice(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape) {
        List<WorkflowTaskEntity> taches = workflowTacheRepository
                .findByWorkflowInstanceIdAndEtapeDefinitionId(instance.getId(), etape.getId());
        boolean dOffice = !taches.isEmpty() && taches.stream()
                .allMatch(t -> t.getStatut() == StatutWorkflowTache.APPROUVED);
        if (dOffice) {
            evaluerProgressionEtape(instance, etape, DecisionDuMoteur.SYSTEME, "Validation automatique par le système");
        }
    }

    private java.util.Map<String, Object> ensureCurrentData(WorkflowTaskEntity tache) {
        if (tache.getCurrentData() == null) {
            tache.setCurrentData(new java.util.HashMap<>());
        }
        return tache.getCurrentData();
    }

    private static String posteLisible(WorkflowEtapeActeurDefinitionEntity acteur) {
        if (acteur.getPoste() != null) {
            return " (" + acteur.getPoste().getIntitule() + ")";
        }
        return acteur.getValeurAssignation() == null || acteur.getValeurAssignation().isBlank()
                ? "" : " (" + acteur.getValeurAssignation() + ")";
    }

    private static boolean aLaPermission(UserData userData, Permissions permission) {
        return userData != null && userData.permissions() != null && userData.permissions().contains(permission);
    }

    /** Assigné d'une tâche, pour la trace d'une substitution. */
    private static String assigneDe(WorkflowTaskEntity tache) {
        if (tache.getAssigneUser() != null) {
            return tache.getAssigneUser().getUsername();
        }
        if (tache.getAssigneEmploye() != null) {
            return "l'employé " + tache.getAssigneEmploye().getMatricule();
        }
        if (tache.getAssignePoste() != null) {
            return "le poste " + tache.getAssignePoste().getCodePoste();
        }
        return "l'assigné de la tâche";
    }

    /**
     * Trace une action faite au titre de {@code WORKFLOW_SUBSTITUTION}, dans
     * l'historique du circuit et dans l'audit ClickHouse.
     */
    private void tracerSubstitution(WorkflowInstanceEntity instance, String etapeCode, UUID acteurId, String commentaire) {
        log.warn("Substitution sur l'instance {} par {} : {}", instance.getId(), acteurId, commentaire);
        enregistrerAudit(instance, etapeCode, acteurId, ActionWorkflowAudit.SUBSTITUTION, null, commentaire);
        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .instanceId(instance.getId())
                .definitionId(instance.getWorkflowDefinition() != null ? instance.getWorkflowDefinition().getId() : null)
                .acteurId(acteurId)
                .userId(acteurId != null ? acteurId.toString() : null)
                .actionType("SUBSTITUTION")
                .commentaire(commentaire)
                .timestamp(java.time.LocalDateTime.now())
                .build());
    }

    private void enregistrerAudit(WorkflowInstanceEntity instance, String etapeCode, UUID acteurId, ActionWorkflowAudit action, WorkflowDecision decision, String commentaire) {
        WorkflowHistoriqueAuditEntity audit = WorkflowHistoriqueAuditEntity.builder()
                .id(UUID.randomUUID())
                .workflowInstance(instance)
                .etapeCode(etapeCode)
                .acteurId(acteurId)
                .action(action)
                .decision(decision)
                .commentaire(commentaire)
                .horodatage(Instant.now())
                .build();

        workflowHistoriqueAuditRepository.save(audit);
        MetriquesWorkflow.action(codeCircuitDe(instance), action);
    }

    private static String codeCircuitDe(WorkflowInstanceEntity instance) {
        return instance != null && instance.getWorkflowDefinition() != null
                ? instance.getWorkflowDefinition().getCodeCircuit() : null;
    }

    @Transactional(readOnly = true)
    public Page<WorkflowTacheResponse> getMesTaches(StatutWorkflowTache statut, Pageable pageable) {
        return getMesTaches(statut, null, null, false, pageable);
    }

    /**
     * Une page de la boîte de réception de la personne connectée.
     *
     * @param domaine   domaine du circuit ; {@code null} = tous
     * @param recherche texte libre (intitulé du circuit ou de l'étape, dossier,
     *                  unité, demandeur) ; vide ou {@code null} = aucun filtre
     * @param enRetard  ne garder que les tâches dont l'échéance est passée
     */
    @Transactional(readOnly = true)
    public Page<WorkflowTacheResponse> getMesTaches(StatutWorkflowTache statut, WorkflowDomaine domaine,
                                                     String recherche, boolean enRetard, Pageable pageable) {
        StatutWorkflowTache st = statut != null ? statut : StatutWorkflowTache.PENDING;
        UserData userData = utilsService.getCurrentUserData();
        return workflowTacheRepository.findBoiteDeReception(
                        UUID.fromString(userData.userId()), postesDe(userData), st,
                        domaine == null, domaine != null ? domaine : WorkflowDomaine.GOUVERNANCE,
                        motifRecherche(recherche), enRetard, Instant.now(), pageable)
                .map(this::mapToTacheResponse);
    }

    /**
     * Compteurs de la boîte de réception de la personne connectée, calculés sur
     * le même périmètre que {@link #getMesTaches} : total, tâches en retard, et
     * nombre de tâches par domaine de circuit.
     */
    @Transactional(readOnly = true)
    public SyntheseBoiteReceptionResponse getSyntheseMesTaches(StatutWorkflowTache statut) {
        StatutWorkflowTache st = statut != null ? statut : StatutWorkflowTache.PENDING;
        UserData userData = utilsService.getCurrentUserData();
        List<Object[]> lignes = workflowTacheRepository.syntheseBoiteDeReception(
                UUID.fromString(userData.userId()), postesDe(userData), st, Instant.now());
        long total = 0;
        long enRetard = 0;
        Map<WorkflowDomaine, Long> parDomaine = new java.util.EnumMap<>(WorkflowDomaine.class);
        for (Object[] ligne : lignes) {
            long nombre = ((Number) ligne[1]).longValue();
            long retard = ligne[2] != null ? ((Number) ligne[2]).longValue() : 0L;
            total += nombre;
            enRetard += retard;
            if (ligne[0] instanceof WorkflowDomaine domaine) {
                parDomaine.merge(domaine, nombre, Long::sum);
            }
        }
        return new SyntheseBoiteReceptionResponse(total, enRetard, parDomaine);
    }

    /** Motif {@code LIKE} en minuscules ; les jokers saisis sont pris au pied de la lettre. */
    public static String motifRecherche(String recherche) {
        if (recherche == null || recherche.isBlank()) {
            return "%";
        }
        String echappe = recherche.trim().toLowerCase(java.util.Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + echappe + "%";
    }

    /** Postes occupés par la personne connectée ; jamais vide, pour rester une liste valide en JPQL. */
    private static Set<UUID> postesDe(UserData userData) {
        if (userData.posteData() == null || userData.posteData().isEmpty()) {
            return Set.of(new UUID(0, 0));
        }
        return userData.posteData().stream().map(p -> UUID.fromString(p.id())).collect(Collectors.toSet());
    }

    private String resolveActorUsername(UUID acteurId) {
        if (acteurId == null) {
            return null;
        }
        return userRepository.findById(acteurId).map(UtilisateurEntity::getUsername).orElse(null);
    }

    private String resolveActorPoste(UUID acteurId) {
        if (acteurId == null) {
            return null;
        }
        EmployeEntity emp = employeRepository.findByUtilisateurId(acteurId).orElse(null);
        return resolveActorPoste(emp, null);
    }

    private void assertAuthorizedInstance(WorkflowInstanceEntity entity) {
        if (utilsService == null || org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication() == null) {
            return;
        }
        UserData userData = utilsService.getCurrentUserData();
        UUID connectedUserId = UUID.fromString(userData.userId());
        EmployeEntity emp = employeRepository.findByUtilisateurId(connectedUserId).orElse(null);
        // 1. La supervision est une permission de lecture : elle ouvre la consultation de tout dossier.
        if (aLaPermission(userData, Permissions.WORKFLOW_SUPERVISION)) {
            return;
        }

        // 2. L'agent est l'initiateur du dossier
        if (entity.getInitiateur() != null && entity.getInitiateur().getId().equals(connectedUserId)) {
            return;
        }
        if (emp != null && entity.getInitiateurEmploye() != null && entity.getInitiateurEmploye().getId().equals(emp.getId())) {
            return;
        }

        // 3. L'instance appartient à la cellule de l'agent
        if (emp != null && emp.getUniteOrganisationnelle() != null && entity.getUniteOrganisationnelle() != null) {
            if (emp.getUniteOrganisationnelle().getId().equals(entity.getUniteOrganisationnelle().getId())) {
                return;
            }
        }

        // 4. L'agent possède une tâche sur cette instance (Need-to-Know)
        Set<UUID> postes = postesDe(userData);
        boolean hasTask = entity.getTaches().stream().anyMatch(t ->
                (t.getAssignePoste() != null && postes.contains(t.getAssignePoste().getId()))
                        || (t.getAssigneA() != null && t.getAssigneA().getId().equals(connectedUserId))
                        || (emp != null && t.getAssigneAEmploye() != null && t.getAssigneAEmploye().getId().equals(emp.getId())));

        if (hasTask) {
            return;
        }

        throw new AccesRefuseException("Accès refusé au dossier : vous ne disposez pas des habilitations requises pour consulter cette instance.");
    }

    /**
     * Vérifie le droit de lecture sur une instance de workflow (Superviseur/Admin, Initiateur, Même Unité ou Tâche assignée).
     */
    private WorkflowInstanceEntity getAuthorizedInstance(UUID instanceId) {
        WorkflowInstanceEntity entity = workflowInstanceRepository.findById(instanceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Instance de workflow introuvable: " + instanceId));
        assertAuthorizedInstance(entity);
        return entity;
    }

    /**
     * Consultation d'un dossier avec application stricte du principe Need-to-Know et bypass Superviseurs.
     */
    @Transactional(readOnly = true)
    public WorkflowInstanceResponse getInstanceById(UUID instanceId) {
        WorkflowInstanceEntity instance = getAuthorizedInstance(instanceId);
        WorkflowInstanceResponse dto = mapToInstanceResponse(instance);
        marquerTachesDecidables(instance, dto);
        return dto;
    }

    /**
     * Détail d'un dossier sans le contrôle de lecture : pour les services du
     * module qui ont déjà vérifié un droit sur ce dossier (suspension, reprise).
     */
    @Transactional(readOnly = true)
    WorkflowInstanceResponse detailInstance(UUID instanceId) {
        WorkflowInstanceEntity instance = workflowInstanceRepository.findById(instanceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Instance de workflow introuvable: " + instanceId));
        WorkflowInstanceResponse dto = mapToInstanceResponse(instance);
        marquerTachesDecidables(instance, dto);
        return dto;
    }

    /**
     * Indique, tâche par tâche, si la personne connectée peut la décider depuis
     * le détail du dossier. Reprend les règles de {@link #processHumanValidation}
     * sans la délégation : l'écran n'affiche le bouton qu'à coup sûr, et le
     * serveur refait le contrôle à la décision.
     */
    private void marquerTachesDecidables(WorkflowInstanceEntity instance, WorkflowInstanceResponse dto) {
        if (dto.getTaches() == null || dto.getTaches().isEmpty()) {
            return;
        }
        dto.getTaches().forEach(t -> t.setPeutDecider(false));
        if (utilsService == null || org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication() == null
                || instance.getStatut() != StatutWorkflowInstance.EN_COURS) {
            return;
        }
        UserData userData = utilsService.getCurrentUserData();
        if (userData == null || !aLaPermission(userData, Permissions.WORKFLOW_DECISION)) {
            return;
        }
        UUID moi = UUID.fromString(userData.userId());
        EmployeEntity emp = employeRepository.findByUtilisateurId(moi).orElse(null);
        boolean auteur = (instance.getInitiateur() != null && moi.equals(instance.getInitiateur().getId()))
                || (emp != null && instance.getInitiateurEmploye() != null && emp.getId().equals(instance.getInitiateurEmploye().getId()));
        boolean substitution = aLaPermission(userData, Permissions.WORKFLOW_SUBSTITUTION);
        Set<UUID> postes = postesDe(userData);
        Map<UUID, WorkflowTaskEntity> parId = workflowTacheRepository.findByWorkflowInstanceId(instance.getId()).stream()
                .collect(Collectors.toMap(WorkflowTaskEntity::getId, t -> t));
        for (WorkflowTacheResponse dtoTache : dto.getTaches()) {
            WorkflowTaskEntity tache = parId.get(dtoTache.getId());
            if (tache == null || tache.getStatut() != StatutWorkflowTache.PENDING) {
                continue;
            }
            boolean personnelle = (tache.getAssigneUser() != null && tache.getAssigneUser().getId().equals(moi))
                    || (emp != null && tache.getAssigneEmploye() != null && tache.getAssigneEmploye().getId().equals(emp.getId()));
            if (isRevisionTask(tache)) {
                dtoTache.setPeutDecider(personnelle || substitution);
                continue;
            }
            boolean mienne = tache.getAssignePoste() != null ? postes.contains(tache.getAssignePoste().getId()) : personnelle;
            dtoTache.setPeutDecider(!auteur && (mienne || substitution));
        }
    }

    /**
     * Vérifie que l'utilisateur connecté détient la supervision (WORKFLOW_SUPERVISION), seule
     * habilitation qui ouvre les états techniques ClickHouse / Outbox d'une instance.
     */
    private WorkflowInstanceEntity getAuthorizedClickHouseInstance(UUID instanceId) {
        // Lire les états d'un dossier est de la supervision ; configurer les circuits n'y donne pas accès.
        utilsService.hasPermission(Permissions.WORKFLOW_SUPERVISION);
        return workflowInstanceRepository.findById(instanceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Instance de workflow introuvable: " + instanceId));
    }

    /**
     * Restitue la projection consolidée des données courantes d'une instance (ClickHouse / Outbox, réservé aux profils habilités).
     */
    @Transactional
    public com.sodepa.erp.workflow.presentation.responses.WorkflowCurrentDataResponse getCurrentData(UUID instanceId) {
        WorkflowInstanceEntity entity = getAuthorizedClickHouseInstance(instanceId);
        return workflowStateService.getCurrentData(entity);
    }

    /**
     * Restitue l'historique versionné des états ClickHouse / Outbox d'une instance (réservé aux profils habilités).
     */
    @Transactional
    public List<com.sodepa.erp.workflow.presentation.responses.WorkflowEntityStateResponse> getStateHistory(UUID instanceId) {
        WorkflowInstanceEntity entity = getAuthorizedClickHouseInstance(instanceId);
        return workflowStateService.getStateHistory(entity);
    }



    @Transactional(readOnly = true)
    public Optional<WorkflowInstanceResponse> getInstanceParEntite(String entityName, String entityId) {
        return workflowInstanceRepository.findFirstByEntityNameAndEntityIdOrderByDateInitiationDesc(entityName, entityId)
                .map(entity -> {
                    assertAuthorizedInstance(entity);
                    return mapToInstanceResponse(entity);
                });
    }

    private WorkflowInstanceResponse mapToInstanceResponse(WorkflowInstanceEntity e) {
        List<WorkflowTaskEntity> tachesDuDossier = workflowTacheRepository.findByWorkflowInstanceId(e.getId());
        List<WorkflowTacheResponse> taches = tachesDuDossier.stream()
                .map(this::mapToTacheResponse)
                .collect(Collectors.toList());
        WorkflowDefinitionEntity circuit = e.getWorkflowDefinition();

        return WorkflowInstanceResponse.builder()
                .id(e.getId())
                .definitionId(e.getWorkflowDefinition() != null ? e.getWorkflowDefinition().getId() : null)
                .definitionCode(e.getWorkflowDefinition() != null ? e.getWorkflowDefinition().getCodeCircuit() : null)
                .definitionIntitule(e.getWorkflowDefinition() != null ? e.getWorkflowDefinition().getIntitule() : null)
                .uniteOrganisationnelleId(e.getUniteOrganisationnelle() != null ? e.getUniteOrganisationnelle().getId() : null)
                .uniteOrganisationnelleNom(e.getUniteOrganisationnelle() != null ? e.getUniteOrganisationnelle().getIntitule() : null)
                .entityName(e.getEntityName())
                .entityId(e.getEntityId())
                .initiateurEmployeId(e.getInitiateurEmploye() != null ? e.getInitiateurEmploye().getId() : null)
                .initiateurEmployeMatricule(e.getInitiateurEmploye() != null ? e.getInitiateurEmploye().getMatricule() : null)
                .initiateurEmployeNom(e.getInitiateurEmploye() != null ? e.getInitiateurEmploye().getPrenom() + " " + e.getInitiateurEmploye().getNom() : null)
                .initiateurId(e.getInitiateur() != null ? e.getInitiateur().getId() : null)
                .initiateurNom(e.getInitiateur() != null ? e.getInitiateur().getPrenom() + " " + e.getInitiateur().getNom() : null)
                .statut(e.getStatut())
                .etapeCouranteCode(e.getEtapeCourante() != null ? e.getEtapeCourante().getCodeEtape() : null)
                .etapeCouranteIntitule(e.getEtapeCourante() != null ? e.getEtapeCourante().getIntitule() : null)
                .dateInitiation(e.getDateInitiation())
                .dateCloture(e.getDateCloture())
                .taches(taches)
                .domaine(circuit != null ? circuit.getDomaine() : null)
                .definitionVersion(circuit != null ? circuit.getVersion() : null)
                .essai(estEssai(e))
                .etapes(etapesDuDossier(e, tachesDuDossier))
                .historique(historiqueDuDossier(e))
                .operationsEnAttente(operationsEnAttente.vue(e, false))
                .doublonSignale(doublonSignale(e.getId()).orElse(null))
                .entiteCircuit(circuit != null ? circuit.getEntite() : null)
                .build();
    }

    /**
     * Étapes du circuit vues depuis le dossier, dans l'ordre : les étapes
     * actives, et celles, désactivées depuis, que le dossier a traversées.
     */
    private List<WorkflowInstanceResponse.EtapeInstance> etapesDuDossier(WorkflowInstanceEntity instance,
                                                                        List<WorkflowTaskEntity> taches) {
        if (instance.getWorkflowDefinition() == null) {
            return List.of();
        }
        Map<UUID, List<WorkflowTaskEntity>> parEtape = taches.stream()
                .filter(t -> t.getEtapeDefinition() != null)
                .collect(Collectors.groupingBy(t -> t.getEtapeDefinition().getId()));
        return workflowEtapeRepository.findByWorkflowDefinitionIdOrderByOrdreAsc(instance.getWorkflowDefinition().getId()).stream()
                .filter(etape -> etape.isActif() || parEtape.containsKey(etape.getId()))
                .map(etape -> {
                    List<WorkflowTaskEntity> sesTaches = parEtape.getOrDefault(etape.getId(), List.of());
                    return new WorkflowInstanceResponse.EtapeInstance(etape.getId(), etape.getOrdre(), etape.getCodeEtape(),
                            etape.getIntitule(), etape.getTypeEtape() != null ? etape.getTypeEtape().name() : null,
                            etatEtape(instance, etape),
                            sesTaches.stream().filter(t -> !isRevisionTask(t)).map(WorkflowService::nomValideur)
                                    .filter(Objects::nonNull).distinct().toList());
                })
                .toList();
    }

    private static WorkflowInstanceResponse.EtatEtape etatEtape(WorkflowInstanceEntity instance, WorkflowEtapeDefinitionEntity etape) {
        if (instance.getStatut() == StatutWorkflowInstance.APPROUVE) {
            return WorkflowInstanceResponse.EtatEtape.VALIDEE;
        }
        WorkflowEtapeDefinitionEntity courante = instance.getEtapeCourante();
        if (courante != null && courante.getId().equals(etape.getId())) {
            return switch (instance.getStatut()) {
                case SUSPENDU -> WorkflowInstanceResponse.EtatEtape.EN_PAUSE;
                case REJETE -> WorkflowInstanceResponse.EtatEtape.REJETEE;
                case ANNULE -> WorkflowInstanceResponse.EtatEtape.A_VENIR;
                default -> WorkflowInstanceResponse.EtatEtape.EN_COURS;
            };
        }
        if (courante != null && courante.getOrdre() != null && etape.getOrdre() != null && etape.getOrdre() < courante.getOrdre()) {
            return WorkflowInstanceResponse.EtatEtape.VALIDEE;
        }
        return WorkflowInstanceResponse.EtatEtape.A_VENIR;
    }

    /** « Prénom Nom — Poste », ou le poste seul s'il n'a pas encore de titulaire désigné. */
    static String nomValideur(WorkflowTaskEntity tache) {
        String personne = null;
        if (tache.getAssigneUser() != null) {
            personne = (Objects.toString(tache.getAssigneUser().getPrenom(), "") + " "
                    + Objects.toString(tache.getAssigneUser().getNom(), "")).trim();
            if (personne.isEmpty()) {
                personne = tache.getAssigneUser().getUsername();
            }
        } else if (tache.getAssigneEmploye() != null) {
            personne = (Objects.toString(tache.getAssigneEmploye().getPrenom(), "") + " "
                    + Objects.toString(tache.getAssigneEmploye().getNom(), "")).trim();
        }
        String poste = tache.getAssignePoste() != null ? tache.getAssignePoste().getIntitule() : null;
        if (personne == null || personne.isEmpty()) {
            return poste;
        }
        return poste != null ? personne + " — " + poste : personne;
    }

    /** Journal du dossier, avec le nom de chaque acteur et l'intitulé de l'étape. */
    private List<WorkflowInstanceResponse.EvenementInstance> historiqueDuDossier(WorkflowInstanceEntity instance) {
        List<WorkflowHistoriqueAuditEntity> lignes = workflowHistoriqueAuditRepository
                .findByWorkflowInstanceIdOrderByHorodatageAsc(instance.getId());
        if (lignes.isEmpty()) {
            return List.of();
        }
        Set<UUID> acteurs = lignes.stream().map(WorkflowHistoriqueAuditEntity::getActeurId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<UUID, UtilisateurEntity> comptes = userRepository.findAllById(acteurs).stream()
                .collect(Collectors.toMap(UtilisateurEntity::getId, u -> u, (a, b) -> a));
        Map<String, String> intitules = new HashMap<>();
        if (instance.getWorkflowDefinition() != null) {
            workflowEtapeRepository.findByWorkflowDefinitionIdOrderByOrdreAsc(instance.getWorkflowDefinition().getId())
                    .forEach(etape -> intitules.put(etape.getCodeEtape(), etape.getIntitule()));
        }
        return lignes.stream()
                .map(ligne -> new WorkflowInstanceResponse.EvenementInstance(ligne.getId(), ligne.getAction(),
                        ligne.getDecision(), ligne.getEtapeCode(), intitules.get(ligne.getEtapeCode()), ligne.getActeurId(),
                        nomActeur(ligne.getActeurId(), comptes), ligne.getCommentaire(), ligne.getHorodatage()))
                .toList();
    }

    private static String nomActeur(UUID acteurId, Map<UUID, UtilisateurEntity> comptes) {
        if (acteurId == null) {
            return null;
        }
        if (DecisionDuMoteur.SYSTEME.equals(acteurId)) {
            return "Système";
        }
        UtilisateurEntity compte = comptes.get(acteurId);
        if (compte == null) {
            return null;
        }
        String nom = (Objects.toString(compte.getPrenom(), "") + " " + Objects.toString(compte.getNom(), "")).trim();
        return nom.isEmpty() ? compte.getUsername() : nom;
    }

    /** Comparaison d'une demande sur un circuit ; rien pour un autre dossier. */
    private com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse comparaisonCircuit(WorkflowInstanceEntity instance) {
        if (instance == null || comparaisonCircuits == null
                || !com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit.OPERATION.equals(instance.getEntityName())
                || com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.circuitDeLaCle(instance.getEntityId()).isEmpty()) {
            return null;
        }
        com.sodepa.erp.workflow.application.gouvernance.ComparaisonCircuits comparaison = comparaisonCircuits.getIfAvailable();
        return comparaison == null ? null
                : comparaison.comparer(workflowSnapshotMerger.parseMap(instance.getDonneesContexte())).orElse(null);
    }

    private WorkflowTacheResponse mapToTacheResponse(WorkflowTaskEntity t) {
        String champsModifiables = null;
        if (t.getEtapeActeur() != null && t.getEtapeActeur().getDonnees() != null && !t.getEtapeActeur().getDonnees().isEmpty()) {
            champsModifiables = String.join(",", t.getEtapeActeur().getDonnees().keySet());
        }
        Map<String, Object> taskData = t.getCurrentData();
        Map<String, Object> donneesDossier = null;
        if ((taskData == null || taskData.isEmpty()) && t.getWorkflowInstance() != null) {
            try {
                Map<String, Object> cachedOrLive = workflowStateService.getCachedOrLiveDomainData(t.getWorkflowInstance());
                if (cachedOrLive != null && !cachedOrLive.isEmpty()) {
                    taskData = cachedOrLive;
                    donneesDossier = cachedOrLive;
                }
            } catch (Exception ignored) {
            }
        }
        boolean enAttente = t.getStatut() == StatutWorkflowTache.PENDING;
        ValidationStepActionMode mode = t.getModeActionValidation();
        List<ChampModifiableResponse> champsModifiablesDecrits = null;
        if (enAttente) {
            if (donneesDossier == null && ChampsModifiables.champsPermis(mode) && t.getWorkflowInstance() != null) {
                try {
                    donneesDossier = workflowStateService.getCachedOrLiveDomainData(t.getWorkflowInstance());
                } catch (Exception indisponible) {
                    donneesDossier = Map.of();
                }
            }
            champsModifiablesDecrits = champsDeLaTache(t, donneesDossier);
        }
        return WorkflowTacheResponse.builder()
                .id(t.getId())
                .instanceId(t.getWorkflowInstance().getId())
                .acteurDefinitionId(t.getEtapeActeur() != null ? t.getEtapeActeur().getId() : null)
                .domaine(t.getWorkflowInstance().getWorkflowDefinition() != null
                        ? t.getWorkflowInstance().getWorkflowDefinition().getDomaine() : null)
                .definitionIntitule(t.getWorkflowInstance().getWorkflowDefinition() != null
                        ? t.getWorkflowInstance().getWorkflowDefinition().getIntitule() : null)
                .intituleAction(t.getIntituleAction() != null ? t.getIntituleAction() : (t.getEtapeDefinition() != null ? t.getEtapeDefinition().getIntitule() : null))
                .obligatoire(t.isObligatoire())
                .entityName(t.getWorkflowInstance().getEntityName())
                .entityId(t.getWorkflowInstance().getEntityId())
                .etapeCode(t.getEtapeDefinition() != null ? t.getEtapeDefinition().getCodeEtape() : null)
                .etapeIntitule(t.getEtapeDefinition() != null ? t.getEtapeDefinition().getIntitule() : null)
                .assigneAEmployeId(t.getAssigneAEmploye() != null ? t.getAssigneAEmploye().getId() : null)
                .assigneAEmployeMatricule(t.getAssigneAEmploye() != null ? t.getAssigneAEmploye().getMatricule() : null)
                .assigneAEmployeNom(t.getAssigneAEmploye() != null ? t.getAssigneAEmploye().getPrenom() + " " + t.getAssigneAEmploye().getNom() : null)
                .assigneAEmployePoste(posteDe(t.getAssigneAEmploye()) != null
                        ? posteDe(t.getAssigneAEmploye()).getIntitule()
                        : (t.getAssignePoste() != null ? t.getAssignePoste().getIntitule() : null))
                .assigneAId(t.getAssigneA() != null ? t.getAssigneA().getId() : null)
                .assigneANom(t.getAssigneA() != null ? t.getAssigneA().getPrenom() + " " + t.getAssigneA().getNom() : null)
                .statut(t.getStatut())
                .decision(t.getDecision())
                .commentaire(t.getCommentaire())
                .dateCreation(t.getDateCreation())
                .dateEcheance(t.getDateEcheance())
                .dateDecision(t.getDateDecision())
                .champsModifiablesAutorises(champsModifiables)
                .modeActionValidation(t.getModeActionValidation())
                .pieceJointeUri(t.getPieceJointeUri())
                .champsModifiesJson(t.getChampsModifiesJson())
                .currentData(taskData)
                .fichierObligatoire(enAttente ? ChampsModifiables.fichierObligatoire(mode) : null)
                .fichierPermis(enAttente ? ChampsModifiables.fichierPermis(mode) : null)
                .modificationObligatoire(enAttente ? ChampsModifiables.modificationObligatoire(mode) : null)
                .champsModifiables(champsModifiablesDecrits)
                .etapeOrdre(rangEtape(t))
                .totalEtapesActives(t.getWorkflowInstance().getWorkflowDefinition() != null
                        ? (int) t.getWorkflowInstance().getWorkflowDefinition().getEtapes().stream()
                                .filter(WorkflowEtapeDefinitionEntity::isActif).count()
                        : null)
                .initiateurNom(nomInitiateur(t.getWorkflowInstance()))
                .uniteOrganisationnelleNom(t.getWorkflowInstance().getUniteOrganisationnelle() != null
                        ? t.getWorkflowInstance().getUniteOrganisationnelle().getIntitule() : null)
                .entiteACreer(enAttente && !isRevisionTask(t) ? operationsEnAttente.formulaire(t).orElse(null) : null)
                .operationsEnAttente(enAttente ? operationsEnAttente.vue(t.getWorkflowInstance(), isRevisionTask(t)) : null)
                .doublonSignale(enAttente ? doublonSignale(t.getWorkflowInstance().getId()).orElse(null) : null)
                .comparaisonCircuit(enAttente ? comparaisonCircuit(t.getWorkflowInstance()) : null)
                .correctionEnAttentePossible(enAttente && isRevisionTask(t)
                        ? operationsEnAttente.enAttente(t.getWorkflowInstance().getId()).stream()
                                .anyMatch(o -> o.getNature() == WorkflowOperationEnAttenteEntity.Nature.CREATION)
                        : null)
                .build();
    }

    /** Nom complet d'un compte, à défaut son identifiant de connexion. */
    private String nomDuCompte(UUID compteId, String parDefaut) {
        return userRepository.findById(compteId)
                .map(u -> ((u.getPrenom() != null ? u.getPrenom() + " " : "") + (u.getNom() != null ? u.getNom() : "")).trim())
                .filter(nom -> !nom.isBlank())
                .orElse(parDefaut);
    }

    /**
     * Champs qu'une étape peut créer ou modifier sur un type d'entité, pour l'éditeur de circuit.
     *
     * @param usage     CREATION (formulaire de création du type) ou MODIFICATION (champs de l'entité du circuit)
     * @param circuitId circuit dont on configure les étapes : pour un document GED, ses types de document
     */
    @Transactional(readOnly = true)
    public List<ChampModifiableResponse> champsEntite(String type, String usage, UUID circuitId) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_LIRE);
        if (catalogueEntites.trouver(type).isEmpty()) {
            throw new RessourceIntrouvableException("Type d'entité inconnu : " + type);
        }
        return "CREATION".equalsIgnoreCase(usage)
                ? operationsEnAttente.champsCreation(type)
                : operationsEnAttente.champsModification(type, circuitId);
    }

    /**
     * Liste avec recherche pour un champ qui désigne une entité, dans une tâche
     * en attente : celui de l'entité saisie à l'étape, d'une entité en attente
     * que l'initiateur corrige ({@code operationId}), ou d'un champ à modifier.
     */
    @Transactional(readOnly = true)
    public List<com.sodepa.erp.workflow.presentation.responses.OptionReferenceResponse> rechercherReferences(
            UUID tacheId, String champ, UUID operationId, String recherche) {
        utilsService.hasPermission(Permissions.WORKFLOW_DECISION);
        WorkflowTaskEntity tache = workflowTacheRepository.findById(tacheId)
                .orElseThrow(() -> new RessourceIntrouvableException("Tâche introuvable : " + tacheId));
        if (tache.getStatut() != StatutWorkflowTache.PENDING) {
            throw new ConflitMetierException("TACHE_CLOSE", "Cette tâche n'attend plus de décision.");
        }
        WorkflowInstanceEntity instance = tache.getWorkflowInstance();
        exigerTacheDecidable(tache, instance);
        String typeSaisi;
        List<ChampModifiableResponse> champs;
        if (operationId != null) {
            WorkflowOperationEnAttenteEntity op = operationsEnAttente.enAttente(instance.getId()).stream()
                    .filter(o -> o.getId().equals(operationId) && o.getNature() == WorkflowOperationEnAttenteEntity.Nature.CREATION)
                    .findFirst()
                    .orElseThrow(() -> new RessourceIntrouvableException("Saisie en attente introuvable : " + operationId));
            typeSaisi = op.getTypeEntite();
            champs = operationsEnAttente.champsDeLEtape(op.getEtapeDefinition(), instance);
        } else if (tache.getEtapeDefinition() != null && tache.getEtapeDefinition().getEntiteACreer() != null
                && !isRevisionTask(tache)) {
            typeSaisi = tache.getEtapeDefinition().getEntiteACreer();
            champs = operationsEnAttente.champsDeLEtape(tache.getEtapeDefinition(), instance);
        } else {
            typeSaisi = instance.getEntityName();
            champs = champsDeLaTache(tache, Map.of());
        }
        ChampModifiableResponse c = champs.stream()
                .filter(x -> x.cle().equals(champ) && x.type() == ChampModifiableResponse.TypeChamp.REFERENCE)
                .findFirst()
                .orElseThrow(() -> new RequeteInvalideException("CHAMP_SANS_LISTE",
                        "Ce champ ne se choisit pas dans une liste : " + champ + "."));
        return operationsEnAttente.rechercher(c.reference(), operationsEnAttente.cleDeReference(typeSaisi, champ),
                recherche);
    }

    /**
     * La liste avec recherche ne sert que celui qui peut décider cette tâche :
     * son valideur (en personne ou par son poste), l'initiateur pour sa tâche
     * de révision, ou un substitut. Mêmes règles que {@link #marquerTachesDecidables}.
     */
    private void exigerTacheDecidable(WorkflowTaskEntity tache, WorkflowInstanceEntity instance) {
        UserData userData = utilsService.getCurrentUserData();
        UUID moi = UUID.fromString(userData.userId());
        EmployeEntity emp = employeRepository.findByUtilisateurId(moi).orElse(null);
        boolean substitution = aLaPermission(userData, Permissions.WORKFLOW_SUBSTITUTION);
        boolean personnelle = (tache.getAssigneUser() != null && tache.getAssigneUser().getId().equals(moi))
                || (emp != null && tache.getAssigneEmploye() != null && tache.getAssigneEmploye().getId().equals(emp.getId()));
        boolean autorise;
        if (isRevisionTask(tache)) {
            autorise = personnelle || substitution;
        } else {
            boolean auteur = (instance.getInitiateur() != null && moi.equals(instance.getInitiateur().getId()))
                    || (emp != null && instance.getInitiateurEmploye() != null
                    && emp.getId().equals(instance.getInitiateurEmploye().getId()));
            boolean mienne = tache.getAssignePoste() != null
                    ? postesDe(userData).contains(tache.getAssignePoste().getId()) : personnelle;
            autorise = !auteur && (mienne || substitution);
        }
        if (!autorise) {
            throw new AccesRefuseException("Cette tâche ne vous est pas confiée : sa liste de choix ne vous est pas ouverte.");
        }
    }

    /** Rang de l'étape de la tâche parmi les étapes actives, ou {@code null} si inconnu. */
    private static Integer rangEtape(WorkflowTaskEntity t) {
        WorkflowEtapeDefinitionEntity etape = t.getEtapeDefinition();
        WorkflowDefinitionEntity def = t.getWorkflowInstance().getWorkflowDefinition();
        if (etape == null || def == null || etape.getOrdre() == null) {
            return null;
        }
        return 1 + (int) def.getEtapes().stream()
                .filter(WorkflowEtapeDefinitionEntity::isActif)
                .filter(e -> e.getOrdre() != null && e.getOrdre() < etape.getOrdre())
                .count();
    }

    private static String nomInitiateur(WorkflowInstanceEntity instance) {
        if (instance.getInitiateurEmploye() != null) {
            return (Objects.toString(instance.getInitiateurEmploye().getPrenom(), "") + " "
                    + Objects.toString(instance.getInitiateurEmploye().getNom(), "")).trim();
        }
        if (instance.getInitiateur() != null) {
            return (Objects.toString(instance.getInitiateur().getPrenom(), "") + " "
                    + Objects.toString(instance.getInitiateur().getNom(), "")).trim();
        }
        return null;
    }


    // ═══════════════════════════════════════════════════════════════════════
    // GESTION ET CYCLE DE VIE DES DÉFINITIONS, ÉTAPES ET VALIDATEURS
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Crée une nouvelle définition de workflow avec ses étapes et ses validateurs multi-rôles.
     */
    @Transactional
    public WorkflowDefinitionResponse creerDefinition(CreerWorkflowDefinitionRequest request) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_CREER);
        // Un circuit naît brouillon ; le mettre en service tout de suite, c'est aussi l'activer.
        if (request.isActif()) {
            utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_ACTIVER);
        }
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits ecran = gouvernanceSiDemandeEcran();
        if (ecran != null && !creationHorsValidation()) {
            // La création elle-même part en validation : contrôlée dès la demande, appliquée à l'approbation.
            return ecran.creer(request);
        }
        if (ecran != null) {
            // Administrateur système, sans circuit dédié en service : le même contrôle, doublon à motiver.
            creationsSousCircuit.getObject().exiger(
                    com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.TYPE, request);
        }
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = request.isActif() ? ecran : null;
        if (gouvernance == null) {
            return creer(request, request.isActif(), request.isActif());
        }
        // Depuis un écran : le brouillon s'enregistre, vérifié comme s'il entrait en service,
        // et sa mise en service part en validation.
        WorkflowDefinitionResponse brouillon = dansUneTransactionSeparee(() -> creer(request, false, true));
        return gouvernance.mettreEnService(brouillon.getId(), brouillon.getVersion());
    }

    /**
     * @param actif            le circuit entre en service à sa création
     * @param reglesDuService  vérifier les règles de mise en service
     */
    private WorkflowDefinitionResponse creer(CreerWorkflowDefinitionRequest request, boolean actif, boolean reglesDuService) {
        WorkflowDefinitionEntity def = construire(request, actif, reglesDuService, nouveauCodeCircuit());
        def = workflowDefinitionRepository.save(def);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(def.getId())
                .metierCode(def.getMetier() != null ? def.getMetier().getCode() : null)
                .uniteId(def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null)
                .actionType("CREATION_DEFINITION")
                .commentaire("Création du circuit de workflow: " + def.getCode())
                .timestamp(java.time.LocalDateTime.now())
                .build());

        return mapToDefinitionResponse(def);
    }

    /**
     * Seul un administrateur système (droit {@code SYSTEM_CONFIG}) crée ou
     * duplique un circuit sans validation, et seulement tant qu'aucun circuit
     * dédié à cette création n'est en service : il faut bien créer les
     * premiers circuits. Ensuite, sa création part en validation comme celle
     * de tout autre.
     */
    public boolean creationHorsValidation() {
        return utilsService.detientUnePermission(Permissions.SYSTEM_CONFIG)
                && workflowDefinitionRepository.actifsSurOperation(
                        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.CREER).isEmpty();
    }

    /**
     * Contrôle une création de circuit sans rien écrire : le circuit est
     * construit et vérifié comme à sa création, puis abandonné. Un refus ne
     * condamne pas la transaction du contrôle qui l'appelle : il y est relevé.
     */
    @Transactional(readOnly = true, noRollbackFor = RuntimeException.class)
    public void verifierCreationDefinition(CreerWorkflowDefinitionRequest request) {
        construire(request, request.isActif(), request.isActif(), "VERIFICATION");
    }

    /** Contrôle une création de circuit sans rien écrire : refus et doublons, champ par champ. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierCreationCircuit(CreerWorkflowDefinitionRequest request) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_CREER);
        return creationsSousCircuit.getObject().verifier(
                com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.TYPE, request);
    }

    /** Contrôle une copie de circuit sans rien écrire. */
    public com.sodepa.erp.share.doublons.VerificationCreation verifierDuplicationCircuit(UUID id, String intitule) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_DUPLIQUER);
        return creationsSousCircuit.getObject().verifier(
                com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.TYPE,
                new com.sodepa.erp.workflow.application.gouvernance.DuplicationCircuit(id, intitule, null));
    }

    /** Création appliquée : à l'approbation de sa demande. */
    @Transactional
    public WorkflowDefinitionResponse appliquerCreationDefinition(CreerWorkflowDefinitionRequest request) {
        return creer(request, request.isActif(), request.isActif());
    }

    /** Circuit construit et vérifié, pas encore enregistré. */
    private WorkflowDefinitionEntity construire(CreerWorkflowDefinitionRequest request, boolean actif, boolean reglesDuService,
                                                String code) {

        WorkflowMetierEntity metier = null;
        if (request.getMetierId() != null) {
            metier = workflowMetierRepository.findById(request.getMetierId()).orElse(null);
        } else if (request.getMetierCode() != null) {
            metier = workflowMetierRepository.findByCode(request.getMetierCode()).orElse(null);
        }

        UniteOrganisationnelleEntity unite = null;
        if (request.getUniteOrganisationnelleId() != null) {
            unite = uniteRepository.findById(request.getUniteOrganisationnelleId())
                    .orElseThrow(() -> new IllegalArgumentException("Unité organisationnelle introuvable avec l'ID: " + request.getUniteOrganisationnelleId()));
        }

        com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit.Cible cible =
                reglesEntite.cible(request.getEntite(), request.getDomaine(), null, false);
        WorkflowDefinitionEntity def = WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .intitule(request.getIntitule())
                .description(request.getDescription())
                .domaine(cible.domaine())
                .entite(cible.entite())
                .operation(operationValidee(cible.entite(), request.getOperation()))
                .entiteFigee(actif)
                .metier(metier)
                .uniteOrganisationnelle(unite)
                .permissionInitiatrice(request.getPermissionInitiatrice())
                .version(1)
                .actif(actif)
                .dateCreation(Instant.now())
                .build();

        peuplerEtapesEtActeurs(def, request.getEtapes());
        if (request.getLanceurs() != null) {
            reglesLanceurs.remplacer(def, request.getLanceurs());
        }
        controleDerniereEtape.verifier(def);
        reglesEntite.verifierEtapes(def);
        verifierLanceurs(def, reglesDuService);
        if (reglesDuService) {
            exigerEtapesDecidables(def);
            exigerSeulActif(def);
        }
        return def;
    }

    /**
     * Modifie un circuit de workflow existant (intitulé, étapes, validateurs, versioning).
     */
    @Transactional
    public WorkflowDefinitionResponse modifierDefinition(UUID id, ModifierWorkflowDefinitionRequest request) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_MODIFIER);
        WorkflowDefinitionEntity def = circuitCourant(id, ARCHIVE_NE_SE_MODIFIE_PAS);
        if (request.getActif() != null && request.getActif() != def.isActif()) {
            utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_ACTIVER);
        }
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = gouvernanceSiDemandeEcran();
        if (gouvernance == null) {
            return appliquerModification(def, request);
        }
        exigerAucuneDemande(def);
        if (def.isActif()) {
            // En service : la modification part en validation, vérifiée dès maintenant sur une copie.
            if (Boolean.FALSE.equals(request.getActif())) {
                throw new ConflitMetierException("HORS_SERVICE_A_PART",
                        "Une modification ne met pas le circuit hors service : utilisez l'action « Mettre hors service ».");
            }
            verifierModification(def, request);
            return gouvernance.modifierEnService(def.getId(), def.getVersion(),
                    com.sodepa.erp.workflow.application.gouvernance.ModificationCircuit.circuit(request));
        }
        if (!Boolean.TRUE.equals(request.getActif())) {
            return appliquerModification(def, request);
        }
        // Brouillon proposé en service : il s'enregistre, et sa mise en service part en validation.
        verifierModification(def, request);
        request.setActif(null);
        WorkflowDefinitionResponse brouillon = dansUneTransactionSeparee(
                () -> appliquerModification(circuitCourant(id, ARCHIVE_NE_SE_MODIFIE_PAS), request));
        return gouvernance.mettreEnService(brouillon.getId(), brouillon.getVersion());
    }

    /**
     * Applique la modification approuvée d'un circuit en service, sur la
     * version vue à la demande. Appelée par le moteur, au nom de l'auteur.
     */
    @Transactional
    public WorkflowDefinitionResponse appliquerModificationEnService(
            UUID id, Integer version, com.sodepa.erp.workflow.application.gouvernance.ModificationCircuit modification) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_MODIFIER);
        WorkflowDefinitionEntity def = circuitCourant(id, ARCHIVE_NE_SE_MODIFIE_PAS);
        exigerVersion(def, version);
        if (modification.circuit() != null) {
            if (modification.circuit().getActif() != null && modification.circuit().getActif() != def.isActif()) {
                utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_ACTIVER);
            }
            return appliquerModification(def, modification.circuit());
        }
        boolean actif = Boolean.TRUE.equals(modification.actif());
        verifierBascule(def, modification.etapeId(), modification.acteurId(), actif);
        if (modification.acteurId() != null) {
            return basculerActeur(def.getId(), modification.etapeId(), modification.acteurId(), actif);
        }
        return basculerEtape(def.getId(), modification.etapeId(), actif);
    }

    /** Essaie la modification sur une copie du circuit : ses règles refusent dès la demande. */
    private void verifierModification(WorkflowDefinitionEntity def, ModifierWorkflowDefinitionRequest request) {
        modifierEnMemoire(copieDeTravail(def), request);
    }

    private WorkflowDefinitionResponse appliquerModification(WorkflowDefinitionEntity def, ModifierWorkflowDefinitionRequest request) {
        // Les dossiers ouverts ou clos gardent le circuit qu'ils ont suivi : on en ouvre une nouvelle version.
        if (request.getEtapes() != null && workflowInstanceRepository.existsByWorkflowDefinitionId(def.getId())) {
            def = nouvelleVersion(def);
        }
        modifierEnMemoire(def, request);
        def = workflowDefinitionRepository.save(def);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(def.getId())
                .actionType("MODIFICATION_DEFINITION")
                .commentaire("Mise à jour du circuit de workflow: " + def.getCode() + " (v" + def.getVersion() + ")")
                .timestamp(java.time.LocalDateTime.now())
                .build());

        return mapToDefinitionResponse(def);
    }

    /** Porte la modification sur le circuit et en vérifie les règles, sans rien enregistrer. */
    private void modifierEnMemoire(WorkflowDefinitionEntity def, ModifierWorkflowDefinitionRequest request) {
        boolean activation = request.getActif() != null && request.getActif() && !def.isActif();
        UUID metierAvant = def.getMetier() != null ? def.getMetier().getId() : null;
        UUID uniteAvant = def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null;

        com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit.Cible cible =
                reglesEntite.cible(request.getEntite(), request.getDomaine(), def.getEntite(), def.isEntiteFigee());
        boolean autreEntite = !Objects.equals(cible.entite(), def.getEntite());
        def.setIntitule(request.getIntitule());
        def.setDescription(request.getDescription());
        def.setDomaine(cible.domaine());
        def.setEntite(cible.entite());
        String operationAvant = def.getOperation();
        if (request.getOperation() != null) {
            def.setOperation(operationValidee(cible.entite(), request.getOperation()));
        } else if (autreEntite) {
            def.setOperation(null);
        }
        boolean autreOperation = !Objects.equals(operationAvant, def.getOperation());
        def.setPermissionInitiatrice(request.getPermissionInitiatrice());
        if (request.getActif() != null) {
            def.setActif(request.getActif());
        }
        def.setVersion(def.getVersion() + 1);

        if (request.getMetierId() != null) {
            def.setMetier(workflowMetierRepository.findById(request.getMetierId()).orElse(null));
        }
        if (request.getUniteOrganisationnelleId() != null) {
            def.setUniteOrganisationnelle(uniteRepository.findById(request.getUniteOrganisationnelleId()).orElse(null));
        }

        if (request.getEtapes() != null) {
            def.getEtapes().clear();
            peuplerEtapesEtActeurs(def, request.getEtapes());
        }
        if (request.getLanceurs() != null) {
            reglesLanceurs.remplacer(def, request.getLanceurs());
        }
        controleDerniereEtape.verifier(def);
        reglesEntite.verifierEtapes(def);
        verifierLanceurs(def, def.isActif() && (activation || request.getLanceurs() != null));
        // Un circuit en service doit le rester : chaque étape active garde un valideur,
        // et il ne rejoint pas l'opération et l'unité d'un autre circuit actif.
        if (def.isActif()) {
            exigerEtapesDecidables(def);
            boolean memeCible = Objects.equals(metierAvant, def.getMetier() != null ? def.getMetier().getId() : null)
                    && Objects.equals(uniteAvant, def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null)
                    && !autreEntite && !autreOperation;
            if (activation || !memeCible) {
                exigerSeulActif(def);
            }
            def.setEntiteFigee(true);
        }
    }

    /** Archive le circuit, avec ses étapes et ses dossiers, et en ouvre une version vierge sous le même code. */
    private WorkflowDefinitionEntity nouvelleVersion(WorkflowDefinitionEntity ancien) {
        WorkflowDefinitionEntity nouveau = WorkflowDefinitionEntity.builder()
                .id(UUID.randomUUID())
                .code(ancien.getCode())
                .entite(ancien.getEntite())
                .operation(ancien.getOperation())
                .entiteFigee(ancien.isEntiteFigee())
                .metier(ancien.getMetier())
                .uniteOrganisationnelle(ancien.getUniteOrganisationnelle())
                .version(ancien.getVersion())
                .actif(ancien.isActif())
                .dateCreation(Instant.now())
                .build();
        copierLanceurs(ancien, nouveau);
        ancien.archiver();
        workflowDefinitionRepository.saveAndFlush(ancien);
        return nouveau;
    }

    /**
     * Construit et rattache les étapes et leurs validateurs à une définition (création et mise à jour).
     */
    private void peuplerEtapesEtActeurs(
            WorkflowDefinitionEntity def,
            List<CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest> etapesReq) {
        if (etapesReq == null) {
            return;
        }
        for (CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest etapeReq : etapesReq) {
            String codeEtape = def.getCode() + "-E" + etapeReq.getOrdre();
            WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder()
                    .id(UUID.randomUUID())
                    .workflowDefinition(def)
                    .ordre(etapeReq.getOrdre())
                    .codeEtape(codeEtape)
                    .intitule(etapeReq.getIntitule())
                    .description(etapeReq.getDescription())
                    .typeEtape(etapeReq.getTypeEtape())
                    .politiqueValidation(etapeReq.getPolitiqueValidation() != null ? etapeReq.getPolitiqueValidation() : PolitiqueValidation.ONLY_ONE_CAN_VALIDATE)
                    .strategieAssignation(strategieDeLEtape(etapeReq))
                    .valeurAssignation(etapeReq.getValeurAssignation())
                    .delaiSlaHeures(etapeReq.getDelaiSlaHeures())
                    .actionDepassementSla(etapeReq.getActionDepassementSla() != null ? etapeReq.getActionDepassementSla() : ActionDepassementSla.RELANCE_EMAIL)
                    .modeActionValidation(etapeReq.getModeActionValidation() != null ? etapeReq.getModeActionValidation() : ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE)
                    .entiteACreer(etapeReq.getEntiteACreer())
                    .champsCreationObligatoires(etapeReq.getChampsCreationObligatoires())
                    .champsCreationSaisis(etapeReq.getChampsCreationSaisis())
                    .actif(true)
                    .build();

            if (etapeReq.getActeurs() != null) {
                for (CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest actReq : etapeReq.getActeurs()) {
                    EmployeEntity emp = actReq.getEmployeId() != null ? employeRepository.findById(actReq.getEmployeId()).orElse(null) : null;
                    UtilisateurEntity usr = actReq.getUtilisateurId() != null ? userRepository.findById(actReq.getUtilisateurId()).orElse(null) : null;
                    UniteOrganisationnelleEntity actUnite = actReq.getUniteOrganisationnelleId() != null ? uniteRepository.findById(actReq.getUniteOrganisationnelleId()).orElse(null) : null;
                    PosteEntity actPoste = actReq.getPosteId() != null
                            ? posteRepository.findById(actReq.getPosteId())
                                    .orElseThrow(() -> new RessourceIntrouvableException("Poste introuvable avec l'ID: " + actReq.getPosteId()))
                            : null;
                    String cibleVal = (actReq.getValeurAssignation() != null && !actReq.getValeurAssignation().isBlank())
                            ? actReq.getValeurAssignation()
                            : etapeReq.getValeurAssignation();

                    WorkflowEtapeActeurDefinitionEntity acteur = WorkflowEtapeActeurDefinitionEntity.builder()
                            .id(UUID.randomUUID())
                            .etapeDefinition(etape)
                            .intituleAction(actReq.getIntituleAction())
                            .employe(emp)
                            .utilisateur(usr)
                            .uniteOrganisationnelle(actUnite)
                            .poste(actPoste)
                            .strategieAssignation(actReq.getStrategieAssignation())
                            .valeurAssignation(cibleVal)
                            .modeActionValidation(actReq.getModeActionValidation() != null ? actReq.getModeActionValidation() : etape.getModeActionValidation())
                            .donnees(actReq.getFields())
                            .obligatoire(actReq.getObligatoire() != null ? actReq.getObligatoire() : true)
                            .delaiSlaHeures(actReq.getDelaiSlaHeures() != null ? actReq.getDelaiSlaHeures() : etape.getDelaiSlaHeures())
                            .actionDepassementSla(actReq.getActionDepassementSla() != null ? actReq.getActionDepassementSla() : etape.getActionDepassementSla())
                            .actif(actReq.getActif() != null ? actReq.getActif() : true)
                            .build();
                    etape.addActeur(acteur);
                }
            }
            def.addEtape(etape);
            if (Boolean.FALSE.equals(etapeReq.getActif())) {
                etape.setActif(false);
            }
        }
        def.recalculerBornes();
    }

    /**
     * Stratégie de l'étape (colonne obligatoire) : celle demandée, sinon celle de son premier
     * valideur, sinon le poste. L'éditeur de circuit ne la saisit qu'au niveau des valideurs.
     */
    private static StrategieAssignation strategieDeLEtape(CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest etapeReq) {
        if (etapeReq.getStrategieAssignation() != null) {
            return etapeReq.getStrategieAssignation();
        }
        return Optional.ofNullable(etapeReq.getActeurs()).orElse(List.of()).stream()
                .map(CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest::getStrategieAssignation)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(StrategieAssignation.POSTE_SPECIFIQUE);
    }

    /**
     * Active ou désactive une étape spécifique d'un circuit de validation.
     */
    @Transactional
    public WorkflowDefinitionResponse changerStatutEtape(UUID definitionId, UUID etapeId, boolean actif) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_MODIFIER);
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = gouvernanceSiDemandeEcran();
        if (gouvernance != null) {
            WorkflowDefinitionEntity def = circuitCourant(definitionId, ARCHIVE_NE_SE_MODIFIE_PAS);
            exigerAucuneDemande(def);
            if (def.isActif()) {
                verifierBascule(def, etapeId, null, actif);
                return gouvernance.modifierEnService(def.getId(), def.getVersion(),
                        com.sodepa.erp.workflow.application.gouvernance.ModificationCircuit.etape(etapeId, actif));
            }
        }
        return basculerEtape(definitionId, etapeId, actif);
    }

    /**
     * Essaie la bascule sur une copie du circuit en service : chaque étape
     * active garde un valideur, et la dernière un valideur capable
     * d'appliquer la décision.
     */
    private void verifierBascule(WorkflowDefinitionEntity def, UUID etapeId, UUID acteurId, boolean actif) {
        WorkflowDefinitionEntity copie = copieDeTravail(def);
        WorkflowEtapeDefinitionEntity etape = copie.getEtapes().stream()
                .filter(e -> e.getId().equals(etapeId))
                .findFirst()
                .orElseThrow(() -> new RessourceIntrouvableException("Étape introuvable sur ce circuit : " + etapeId));
        if (acteurId == null) {
            etape.setActif(actif);
        } else {
            etape.getActeurs().stream()
                    .filter(a -> a.getId().equals(acteurId))
                    .findFirst()
                    .orElseThrow(() -> new RessourceIntrouvableException("Valideur introuvable sur cette étape : " + acteurId))
                    .setActif(actif);
        }
        exigerEtapesDecidables(copie);
        controleDerniereEtape.verifier(copie);
    }

    private WorkflowDefinitionResponse basculerEtape(UUID definitionId, UUID etapeId, boolean actif) {
        WorkflowEtapeDefinitionEntity etape = workflowEtapeRepository.findById(etapeId)
                .orElseThrow(() -> new IllegalArgumentException("Étape introuvable avec l'ID: " + etapeId));
        etape.setActif(actif);
        workflowEtapeRepository.save(etape);
        // Désactiver la dernière étape fait de la précédente l'étape finale.
        workflowDefinitionRepository.findById(definitionId).ifPresent(controleDerniereEtape::verifier);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(definitionId)
                .etapeId(etapeId)
                .actionType("STATUT_ETAPE")
                .commentaire("Statut de l'étape " + etape.getCodeEtape() + " changé à: " + (actif ? "ACTIF" : "INACTIF"))
                .timestamp(java.time.LocalDateTime.now())
                .build());

        WorkflowDefinitionEntity def = workflowDefinitionRepository.findById(definitionId)
                .orElseThrow(() -> new IllegalArgumentException("Définition introuvable: " + definitionId));
        return mapToDefinitionResponse(def);
    }

    /**
     * Active ou désactive un validateur spécifique d'une étape de workflow.
     */
    @Transactional
    public WorkflowDefinitionResponse changerStatutActeur(UUID definitionId, UUID etapeId, UUID acteurId, boolean actif) {
        utilsService.hasPermission(Permissions.WORKFLOW_CIRCUIT_MODIFIER);
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits gouvernance = gouvernanceSiDemandeEcran();
        if (gouvernance != null) {
            WorkflowDefinitionEntity def = circuitCourant(definitionId, ARCHIVE_NE_SE_MODIFIE_PAS);
            exigerAucuneDemande(def);
            if (def.isActif()) {
                verifierBascule(def, etapeId, acteurId, actif);
                return gouvernance.modifierEnService(def.getId(), def.getVersion(),
                        com.sodepa.erp.workflow.application.gouvernance.ModificationCircuit.acteur(etapeId, acteurId, actif));
            }
        }
        return basculerActeur(definitionId, etapeId, acteurId, actif);
    }

    private WorkflowDefinitionResponse basculerActeur(UUID definitionId, UUID etapeId, UUID acteurId, boolean actif) {
        WorkflowEtapeActeurDefinitionEntity acteur = workflowEtapeActeurRepository.findById(acteurId)
                .orElseThrow(() -> new IllegalArgumentException("Validateur introuvable avec l'ID: " + acteurId));
        acteur.setActif(actif);
        workflowEtapeActeurRepository.save(acteur);
        workflowDefinitionRepository.findById(definitionId).ifPresent(controleDerniereEtape::verifier);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .definitionId(definitionId)
                .etapeId(etapeId)
                .acteurId(acteurId)
                .actionType("STATUT_ACTEUR")
                .commentaire("Statut du validateur " + acteur.getIntituleAction() + " changé à: " + (actif ? "ACTIF" : "INACTIF"))
                .timestamp(java.time.LocalDateTime.now())
                .build());

        WorkflowDefinitionEntity def = workflowDefinitionRepository.findById(definitionId)
                .orElseThrow(() -> new IllegalArgumentException("Définition introuvable: " + definitionId));
        return mapToDefinitionResponse(def);
    }

    /**
     * Crée une opération métier dans le registre transversal.
     * Sans {@code WORKFLOW_CONFIG}, le métier reste inactif jusqu'à validation par workflow.
     */
    @Transactional
    public WorkflowMetierResponse creerMetier(CreerWorkflowMetierRequest request, UUID connectedUserId) {
        if (workflowMetierRepository.existsByCode(request.getCode())) {
            throw new IllegalArgumentException("Un métier avec le code [" + request.getCode() + "] existe déjà.");
        }

        UtilisateurEntity user = connectedUserId != null ? userRepository.findById(connectedUserId).orElse(null) : null;
        EmployeEntity emp = connectedUserId != null ? employeRepository.findByUtilisateurId(connectedUserId).orElse(null) : null;

        // Configurer les circuits est le métier de WORKFLOW_CONFIG ; la supervision, en lecture
        // seule, n'exempte plus de la validation d'un nouveau métier.
        boolean exempt = aLaPermission(utilsService.getCurrentUserData(), Permissions.WORKFLOW_CONFIG);

        UniteOrganisationnelleEntity authUnit = null;
        if (request.getAuthorizedUnitId() != null) {
            authUnit = uniteRepository.findById(request.getAuthorizedUnitId()).orElse(null);
        }

        WorkflowMetierEntity metier = WorkflowMetierEntity.builder()
                .id(UUID.randomUUID())
                .code(request.getCode().trim().toUpperCase())
                .title(request.getTitle())
                .description(request.getDescription())
                .domain(request.getDomain())
                .isTransversal(request.getIsTransversal() != null ? request.getIsTransversal() : false)
                .authorizedUnit(authUnit)
                .isActive(exempt ? (request.getIsActive() != null ? request.getIsActive() : true) : false)
                .createdAt(Instant.now())
                .build();

        metier = workflowMetierRepository.save(metier);

        // Sans WORKFLOW_CONFIG, un workflow de création de métier est requis
        if (!exempt && connectedUserId != null) {
            try {
                Map<String, Object> payload = Map.of(
                        "metierId", metier.getId().toString(),
                        "metierCode", metier.getCode(),
                        "title", metier.getTitle()
                );
                demarrerWorkflowMetier(DemarrerWorkflowMetierRequest.builder()
                        .codeMetier("CREATION_METIER")
                        .entityName("WORKFLOW_METIER")
                        .entityId(metier.getId().toString())
                        .employeId(emp != null ? emp.getId() : null)
                        .contexte(payload)
                        .build());
            } catch (Exception e) {
                log.warn("Aucun circuit 'CREATION_METIER' configuré ou erreur de démarrage: {}. Métier enregistré en attente d'activation.", e.getMessage());
            }
        }

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .metierCode(metier.getCode())
                .userId(connectedUserId != null ? connectedUserId.toString() : null)
                .actionType("CREATION_METIER")
                .commentaire("Création du processus métier: " + metier.getCode() + " (Exempté: " + exempt + ")")
                .timestamp(java.time.LocalDateTime.now())
                .build());

        return mapToMetierResponse(metier);
    }

    /**
     * Modifie une opération métier existante.
     */
    @Transactional
    public WorkflowMetierResponse modifierMetier(UUID id, ModifierWorkflowMetierRequest request) {
        WorkflowMetierEntity metier = workflowMetierRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Métier introuvable avec l'ID: " + id));

        metier.setTitle(request.getTitle());
        metier.setDescription(request.getDescription());
        metier.setDomain(request.getDomain());
        if (request.getIsTransversal() != null) {
            metier.setIsTransversal(request.getIsTransversal());
        }
        if (request.getIsActive() != null) {
            metier.setIsActive(request.getIsActive());
        }
        if (request.getAuthorizedUnitId() != null) {
            metier.setAuthorizedUnit(uniteRepository.findById(request.getAuthorizedUnitId()).orElse(null));
        }

        metier = workflowMetierRepository.save(metier);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .metierCode(metier.getCode())
                .actionType("MODIFICATION_METIER")
                .commentaire("Mise à jour du processus métier: " + metier.getCode())
                .timestamp(java.time.LocalDateTime.now())
                .build());

        return mapToMetierResponse(metier);
    }

    /**
     * Active ou désactive une opération métier.
     */
    @Transactional
    public WorkflowMetierResponse changerStatutMetier(UUID id, boolean isActive) {
        utilsService.hasPermission(Permissions.WORKFLOW_CONFIG);
        WorkflowMetierEntity metier = workflowMetierRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Métier introuvable avec l'ID: " + id));
        metier.setIsActive(isActive);
        metier = workflowMetierRepository.save(metier);

        auditClickHouseAsync(WorkflowEventMessageInput.builder()
                .id(UUID.randomUUID())
                .metierCode(metier.getCode())
                .actionType("STATUT_METIER")
                .commentaire("Statut du métier " + metier.getCode() + " changé à: " + (isActive ? "ACTIF" : "INACTIF"))
                .timestamp(java.time.LocalDateTime.now())
                .build());

        return mapToMetierResponse(metier);
    }

    private String resolveEtapeValeurAssignation(WorkflowEtapeDefinitionEntity et) {
        if (et.getValeurAssignation() != null && !et.getValeurAssignation().isBlank()) {
            return et.getValeurAssignation();
        }
        StrategieAssignation strat = et.getStrategieAssignation();
        if ((strat == StrategieAssignation.POSTE_SPECIFIQUE || strat == StrategieAssignation.ROLE_KEYCLOAK)
                && et.getActeurs() != null) {
            return et.getActeurs().stream()
                    .map(WorkflowEtapeActeurDefinitionEntity::getValeurAssignation)
                    .filter(v -> v != null && !v.isBlank())
                    .findFirst()
                    .orElse(null);
        }
        return null;
    }

    private WorkflowDefinitionResponse mapToDefinitionResponse(WorkflowDefinitionEntity def) {
        return mapToDefinitionResponse(def, demandesEnAttente(List.of(def.getId())));
    }

    private WorkflowDefinitionResponse mapToDefinitionResponse(WorkflowDefinitionEntity def,
            Map<UUID, com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.DemandeEnAttente> demandesEnAttente) {
        com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits.DemandeEnAttente demande = demandesEnAttente.get(def.getId());
        List<WorkflowDefinitionResponse.WorkflowEtapeResponse> etapes = def.getEtapes().stream()
                .map(et -> {
                    List<WorkflowDefinitionResponse.WorkflowEtapeActeurResponse> acteursDto = et.getActeurs() != null
                            ? et.getActeurs().stream()
                            .map(act -> WorkflowDefinitionResponse.WorkflowEtapeActeurResponse.builder()
                                    .id(act.getId())
                                    .intituleAction(act.getIntituleAction())
                                    .employeId(act.getEmploye() != null ? act.getEmploye().getId() : null)
                                    .employeMatricule(act.getEmploye() != null ? act.getEmploye().getMatricule() : null)
                                    .employeNom(act.getEmploye() != null ? act.getEmploye().getPrenom() + " " + act.getEmploye().getNom() : null)
                                    .utilisateurId(act.getUtilisateur() != null ? act.getUtilisateur().getId() : null)
                                    .utilisateurNom(act.getUtilisateur() != null ? act.getUtilisateur().getPrenom() + " " + act.getUtilisateur().getNom() : null)
                                    .uniteOrganisationnelleId(act.getUniteOrganisationnelle() != null ? act.getUniteOrganisationnelle().getId() : null)
                                    .uniteOrganisationnelleNom(act.getUniteOrganisationnelle() != null ? act.getUniteOrganisationnelle().getIntitule() : null)
                                    .posteId(act.getPoste() != null ? act.getPoste().getId() : null)
                                    .posteCode(act.getPoste() != null ? act.getPoste().getCodePoste() : null)
                                    .posteIntitule(act.getPoste() != null ? act.getPoste().getIntitule() : null)
                                    .strategieAssignation(act.getStrategieAssignation() != null ? act.getStrategieAssignation().name() : null)
                                    .valeurAssignation(act.getValeurAssignation())
                                    .obligatoire(act.isObligatoire())
                                    .delaiSlaHeures(act.getDelaiSlaHeures())
                                    .modeActionValidation(act.getModeActionValidation() != null ? act.getModeActionValidation().name() : null)
                                    .fields(act.getDonnees() != null ? new LinkedHashMap<>(act.getDonnees()) : null)
                                    .actif(act.isActif())
                                    .build())
                            .collect(Collectors.toList())
                            : Collections.emptyList();

                    String valeurAssignationEtape = resolveEtapeValeurAssignation(et);

                    return WorkflowDefinitionResponse.WorkflowEtapeResponse.builder()
                            .id(et.getId())
                            .ordre(et.getOrdre())
                            .codeEtape(et.getCodeEtape())
                            .intitule(et.getIntitule())
                            .description(et.getDescription())
                            .typeEtape(et.getTypeEtape() != null ? et.getTypeEtape().name() : null)
                            .politiqueValidation(et.getPolitiqueValidation() != null ? et.getPolitiqueValidation().name() : null)
                            .strategieAssignation(et.getStrategieAssignation() != null ? et.getStrategieAssignation().name() : null)
                            .valeurAssignation(valeurAssignationEtape)
                            .delaiSlaHeures(et.getDelaiSlaHeures())
                            .actionDepassementSla(et.getActionDepassementSla() != null ? et.getActionDepassementSla().name() : ActionDepassementSla.RELANCE_EMAIL.name())
                            .modeActionValidation(et.getModeActionValidation() != null ? et.getModeActionValidation().name() : ValidationStepActionMode.OPTIONAL_FILE_OR_ATTRIBUTE.name())
                            .autoriserAjoutFichier(et.getAutoriserAjoutFichier())
                            .fichierValidationObligatoire(et.getFichierValidationObligatoire())
                            .actif(et.isActif())
                            .entiteACreer(et.getEntiteACreer())
                            .entiteACreerLibelle(et.getEntiteACreer() != null ? catalogueEntites.libelle(et.getEntiteACreer()) : null)
                            .champsCreationObligatoires(et.getChampsCreationObligatoires() != null
                                    ? List.copyOf(et.getChampsCreationObligatoires()) : List.of())
                            .champsCreationSaisis(et.getChampsCreationSaisis() != null
                                    ? List.copyOf(et.getChampsCreationSaisis()) : null)
                            .acteurs(acteursDto)
                            .build();
                })
                .collect(Collectors.toList());

        return WorkflowDefinitionResponse.builder()
                .id(def.getId())
                .metierId(def.getMetier() != null ? def.getMetier().getId() : null)
                .metierCode(def.getMetier() != null ? def.getMetier().getCode() : null)
                .metierTitle(def.getMetier() != null ? def.getMetier().getTitle() : null)
                .uniteOrganisationnelleId(def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getId() : null)
                .uniteOrganisationnelleNom(def.getUniteOrganisationnelle() != null ? def.getUniteOrganisationnelle().getIntitule() : null)
                .code(def.getCode())
                .intitule(def.getIntitule())
                .description(def.getDescription())
                .domaine(def.getDomaine())
                .entite(def.getEntite())
                .entiteLibelle(catalogueEntites.libelle(def.getEntite()))
                .entiteFigee(def.isEntiteFigee())
                .operation(def.getOperation())
                .operationLibelle(libelleOperation(def.getOperation()))
                .version(def.getVersion())
                .actif(def.isActif())
                .permissionInitiatrice(def.getPermissionInitiatrice())
                .lanceurs(def.getLanceurs().stream()
                        .map(l -> new WorkflowDefinitionResponse.LanceurResponse(
                                l.getPoste() != null ? l.getPoste().getId() : null,
                                l.getUtilisateur() != null ? l.getUtilisateur().getId() : null,
                                l.getUniteOrganisationnelle() != null ? l.getUniteOrganisationnelle().getId() : null,
                                com.sodepa.erp.workflow.application.lanceurs.ReglesLanceurs.libelle(l)))
                        .sorted(Comparator.comparing(WorkflowDefinitionResponse.LanceurResponse::libelle))
                        .toList())
                .etapes(etapes)
                .codeCircuit(def.getCodeCircuit())
                .archive(def.estArchive())
                .dateCreation(def.getDateCreation())
                .demandeEnAttente(demande == null ? null : new WorkflowDefinitionResponse.DemandeEnAttente(
                        demande.demandeId(), demande.operation(), libelleOperation(demande.operation()),
                        demande.instanceId(), demande.soumiseLe()))
                .build();
    }

    private WorkflowMetierResponse mapToMetierResponse(WorkflowMetierEntity m) {
        return WorkflowMetierResponse.builder()
                .id(m.getId())
                .code(m.getCode())
                .title(m.getTitle())
                .description(m.getDescription())
                .domain(m.getDomain())
                .isTransversal(m.isTransversal())
                .authorizedUnitId(m.getAuthorizedUnit() != null ? m.getAuthorizedUnit().getId() : null)
                .authorizedUnitName(m.getAuthorizedUnit() != null ? m.getAuthorizedUnit().getIntitule() : null)
                .isActive(m.isActive())
                .createdAt(m.getCreatedAt())
                .build();
    }

    // =========================================================================
    // METHODES DE CONVERGENCE DIRECTE WORKFLOW UNIVERSEL (REMPLACEMENT MAKER-CHECKER)
    // =========================================================================

    @Transactional
    public UUID submitChange(MakerCheckerEntityName entityName, String entityPk, Map<String, Object> appliedPatch, MakerCheckerOperationType checkerOperationType) {
        return submitChange(entityName, entityPk, appliedPatch, checkerOperationType, null);
    }

    /** Enregistre la demande et ouvre son circuit : l'une ne va pas sans l'autre. */
    @Transactional
    public UUID submitChange(
            MakerCheckerEntityName entityName,
            String entityPk,
            Map<String, Object> appliedPatch,
            MakerCheckerOperationType checkerOperationType,
            String preferredDefinitionCode
    ) {
        return submitChange(entityName, entityPk, appliedPatch, checkerOperationType, preferredDefinitionCode,
                com.sodepa.erp.share.doublons.SignalementDoublon.AUCUN);
    }

    /**
     * Soumission d'une création contrôlée : la demande garde sa clé de doublon,
     * pour que les créations suivantes la reconnaissent, et, si l'auteur l'a
     * maintenue malgré une ressemblance, son motif — tracé dans l'historique du
     * circuit et montré aux valideurs.
     */
    @Transactional
    public UUID submitChange(
            MakerCheckerEntityName entityName,
            String entityPk,
            Map<String, Object> appliedPatch,
            MakerCheckerOperationType checkerOperationType,
            String preferredDefinitionCode,
            com.sodepa.erp.share.doublons.SignalementDoublon doublon
    ) {
        UUID requestId = UUID.randomUUID();

        String makerId = "SYSTEM";
        try {
            if (utilsService != null && utilsService.getCurrentUser() != null && utilsService.getCurrentUser().getUserData().isPresent()) {
                makerId = utilsService.getCurrentUser().getUserData().get().userId();
            }
        } catch (Exception e) {
            log.warn("Impossible de recuperer l'utilisateur connecte pour la soumission: {}", e.getMessage());
        }

        MakerCheckerRequestEntity request = MakerCheckerRequestEntity.builder()
                .id(requestId)
                .entityName(entityName)
                .entityPk(entityPk)
                .makerId(makerId)
                .status(MakerCheckerStatus.PENDING)
                .payload(appliedPatch)
                .checkerOperationType(checkerOperationType)
                .cleDoublon(doublon.cle())
                .motifDoublon(doublon.motif())
                .ressemblances(doublon.confirme() ? ressemblancesEnJson(doublon.ressemblances()) : null)
                .createdAt(Instant.now())
                .expiredAt(Instant.now().plus(makerCheckerDurationDays != null ? makerCheckerDurationDays : 30L, ChronoUnit.DAYS))
                .build();

        request = makerCheckerRequestRepo.save(request);

        // Sans circuit, personne ne verrait la demande : un échec annule la soumission et se dit à l'auteur.
        // Seul un traitement sans utilisateur connecté n'ouvre pas de circuit, faute d'auteur.
        if (!"SYSTEM".equals(makerId)) {
            WorkflowInstanceEntity wfInstance = demarrerWorkflowPourEntite(
                    entityName.name(), entityPk, appliedPatch, request.getId(), checkerOperationType, preferredDefinitionCode);
            request.setWorkflowInstanceId(wfInstance.getId());
            request = makerCheckerRequestRepo.save(request);
            if (doublon.confirme()) {
                enregistrerAudit(wfInstance, wfInstance.getEtapeCourante() != null ? wfInstance.getEtapeCourante().getCodeEtape() : null,
                        UUID.fromString(makerId), ActionWorkflowAudit.INITIATION, null,
                        "Doublon probable maintenu par l'auteur — motif : " + doublon.motif());
            }
        }

        // Publier l'événement de soumission vers ClickHouse via RabbitMQ
        publishMakerCheckerEvent(request, makerId, null);

        return request.getId();
    }

    private List<Map<String, Object>> ressemblancesEnJson(List<com.sodepa.erp.share.doublons.Ressemblance> ressemblances) {
        return ressemblances.stream()
                .map(r -> objectMapper.convertValue(r, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}))
                .toList();
    }

    /** Doublon signalé à la soumission de la demande que porte ce circuit ; vide sinon. */
    public java.util.Optional<com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse> doublonSignale(UUID instanceId) {
        if (instanceId == null) {
            return java.util.Optional.empty();
        }
        return makerCheckerRequestRepo.findByWorkflowInstanceId(instanceId)
                .map(com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse::depuis);
    }

    @Transactional
    public void updateMakerCheckerPayload(UUID requestId, Map<String, Object> consolidatedPayload) {
        if (requestId == null || consolidatedPayload == null || consolidatedPayload.isEmpty()) {
            return;
        }
        makerCheckerRequestRepo.findById(requestId).ifPresent(entity -> {
            Map<String, Object> merged = new LinkedHashMap<>();
            if (entity.getPayload() != null) {
                merged.putAll(entity.getPayload());
            }
            merged.putAll(consolidatedPayload);
            entity.setPayload(merged);
            makerCheckerRequestRepo.save(entity);
        });
    }

    @Transactional
    public UUID directSubmitChange(MakerCheckerEntityName entityName, String entityPk, Map<String, Object> appliedPatch, MakerCheckerOperationType checkerOperationType) {
        return submitChange(entityName, entityPk, appliedPatch, checkerOperationType);
    }

    public void validateOrReject(UUID requestId, MakerCheckerStatus decision, String notes) {
        if (decision != null) {
            String checkerId = "SYSTEM";
            try {
                if (utilsService != null && utilsService.getCurrentUserData() != null && utilsService.getCurrentUserData().userId() != null) {
                    checkerId = utilsService.getCurrentUserData().userId();
                }
            } catch (Exception ignored) {}
            update(requestId, decision, notes, checkerId);
        }
    }

    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findAllByPage(Pageable pageable) {
        return toMakerCheckerPageRecord(makerCheckerRequestRepo.findAll(pageable));
    }

    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findAllByStatusAndByPage(Pageable pageable, MakerCheckerStatus status) {
        return toMakerCheckerPageRecord(makerCheckerRequestRepo.findAllByStatus(status, pageable));
    }

    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findAllByEntityNameAndByPage(Pageable pageable, MakerCheckerEntityName entityName) {
        return toMakerCheckerPageRecord(makerCheckerRequestRepo.findAllByEntityName(entityName, pageable));
    }

    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findAllByEntityNameAndStatusAndByPage(
            Pageable pageable, MakerCheckerEntityName entityName, MakerCheckerStatus status) {
        return toMakerCheckerPageRecord(makerCheckerRequestRepo.findAllByEntityNameAndStatus(entityName, status, pageable));
    }

    @Transactional(readOnly = true)
    public PageRecord<MakerCheckerSmartOutput> findAllToValideByOther(
            Pageable pageable, MakerCheckerEntityName entityName,
            MakerCheckerStatus status, String makerId) {
        return toMakerCheckerPageRecord(makerCheckerRequestRepo.findAllByEntityNameAndStatusAndMakerIdNot(
                entityName, status, makerId, pageable));
    }

    private PageRecord<MakerCheckerSmartOutput> toMakerCheckerPageRecord(Page<MakerCheckerRequestEntity> page) {
        boolean paged = page.getPageable().isPaged();
        return new PageRecord<>(
                page.getContent().stream().map(makerCheckerMapper::toSmartDTO).collect(Collectors.toList()),
                page.isEmpty(),
                page.isFirst(),
                page.isLast(),
                page.getNumber(),
                page.getNumberOfElements(),
                PageableRecord.builder()
                        .offset(paged ? page.getPageable().getOffset() : 0L)
                        .pageNumber(paged ? (long) page.getPageable().getPageNumber() : 0L)
                        .pageSize(paged ? (long) page.getPageable().getPageSize() : 0L)
                        .paged(paged)
                        .sort(page.getPageable().getSort())
                        .unpaged(!paged)
                        .build(),
                page.getSize(),
                page.getSort(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    public MakerCheckerOutput findById(UUID id) {
        MakerCheckerRequestEntity entity = makerCheckerRequestRepo.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande de validation introuvable : " + id));
        return this.mappingMakerChecker(entity);
    }

    /**
     * Demande à trancher par la route d'un type d'objet. Une demande d'un autre
     * type est introuvable (404) : sans ce filtre, la permission de décider sur
     * un type (une dépense de régie, un tiers…) suffisait à valider ou rejeter
     * la demande de n'importe quel autre domaine en passant son identifiant.
     */
    public MakerCheckerOutput findById(UUID id, MakerCheckerEntityName attendu) {
        MakerCheckerRequestEntity entity = makerCheckerRequestRepo.findById(id)
                .filter(demande -> demande.getEntityName() == attendu)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande de validation introuvable : " + id));
        return this.mappingMakerChecker(entity);
    }

    public MakerCheckerOutput findByEntityIdAndEntityName(UUID id, MakerCheckerEntityName entityName) {
        return null;
    }

    @Transactional
    public void update(UUID id, MakerCheckerStatus status, String note, String checkerId) {
        MakerCheckerRequestEntity entity = makerCheckerRequestRepo.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Demande de validation introuvable : " + id));
        exigerDecisionDuMoteur(entity, status);
        entity.setStatus(status);
        entity.setNotes(note);
        entity.setDecidedAt(Instant.now());
        entity.setCheckerId(checkerId);
        entity = makerCheckerRequestRepo.save(entity);

        // Publier l'événement de décision vers ClickHouse via RabbitMQ
        publishMakerCheckerEvent(entity, entity.getMakerId(), checkerId);
    }

    /**
     * Refuse une demande hors de sa période de validité, et la marque expirée.
     *
     * <p>
     * Le marquage passe par une transaction séparée. Auparavant, il était fait
     * dans la transaction de l'appelant, puis une {@code RuntimeException}
     * l'annulait : la demande restait {@code PENDING}, et le client recevait
     * un 500 au lieu d'un refus lisible. L'exception levée est désormais un
     * {@link ConflitMetierException} : 409, code {@code DEMANDE_EXPIREE}.
     * </p>
     */
    /**
     * Une demande ne se tranche qu'à la fin de son circuit, par le moteur :
     * les routes « valider » des modules ne la décident plus directement.
     * Restent hors circuit le mot de passe provisoire, remis sur son propre
     * écran, et la demande d'un traitement automatique, qui n'a pas d'auteur.
     */
    private void exigerDecisionDuMoteur(MakerCheckerRequestEntity demande, MakerCheckerStatus decision) {
        boolean decide = decision == MakerCheckerStatus.ACCEPTED || decision == MakerCheckerStatus.REJECTED;
        boolean horsCircuit = demande.getEntityName() == MakerCheckerEntityName.MOT_DE_PASSE_PROVISOIRE
                || (demande.getWorkflowInstanceId() == null && "SYSTEM".equals(demande.getMakerId()));
        if (decide && !horsCircuit) {
            DecisionDuMoteur.exiger();
        }
    }

    public void validate(UUID id, Instant createdAt, Instant expireAt) {
        Instant now = Instant.now();
        String motif;
        if (createdAt == null || expireAt == null) {
            motif = "Request creation or expiration date is missing";
        } else if (now.isBefore(createdAt)) {
            motif = "Request is not yet valid: current date is before the creation date";
        } else if (now.isAfter(expireAt)) {
            motif = "Request has expired: current date is after the expiration date";
        } else {
            return;
        }

        TransactionTemplate transactionSeparee = new TransactionTemplate(transactionManager);
        transactionSeparee.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transactionSeparee.executeWithoutResult(statut -> update(id, MakerCheckerStatus.EXPIRED, motif, "SYSTEM"));

        throw new ConflitMetierException("DEMANDE_EXPIREE",
                "Cette demande n'est plus valable (délai de validation dépassé) : elle doit être soumise à nouveau.");
    }

    private MakerCheckerOutput mappingMakerChecker(MakerCheckerRequestEntity entity) {
        UserRecordSmartOutput maker = null;
        if (entity.getMakerId() != null) {
            if ("SYSTEM".equals(entity.getMakerId())) {
                maker = UserRecordSmartOutput.builder()
                        .id(UUID.randomUUID())
                        .name("SYSTEM")
                        .image(null)
                        .status(true)
                        .build();
            } else {
                try {
                    UUID uId = UUID.fromString(entity.getMakerId());
                    if (userAdapterInterface != null) {
                        maker = userAdapterInterface.getUserById(uId);
                    }
                    if (maker == null) {
                        java.util.Optional<com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity> uOpt = userRepository.findById(uId);
                        if (uOpt.isPresent()) {
                            com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity u = uOpt.get();
                            maker = UserRecordSmartOutput.builder()
                                    .id(u.getId())
                                    .name(u.getPrenom() != null ? u.getPrenom() + " " + u.getNom() : u.getNom())
                                    .image(u.getPhotoProfile())
                                    .status(u.isActif())
                                    .build();
                        }
                    }
                } catch (Exception ignored) {}
            }
        }
        if (maker == null && !"SYSTEM".equals(entity.getMakerId())) {
            maker = UserRecordSmartOutput.builder()
                    .id(UUID.randomUUID())
                    .name("Utilisateur " + entity.getMakerId())
                    .image(null)
                    .status(true)
                    .build();
        }

        UserRecordSmartOutput checker = null;
        if (entity.getCheckerId() != null) {
            if ("SYSTEM".equals(entity.getCheckerId())) {
                checker = UserRecordSmartOutput.builder()
                        .id(UUID.randomUUID())
                        .name("SYSTEM")
                        .image(null)
                        .status(true)
                        .build();
            } else {
                try {
                    UUID cId = UUID.fromString(entity.getCheckerId());
                    if (userAdapterInterface != null) {
                        checker = userAdapterInterface.getUserById(cId);
                    }
                    if (checker == null) {
                        java.util.Optional<com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity> cOpt = userRepository.findById(cId);
                        if (cOpt.isPresent()) {
                            com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity c = cOpt.get();
                            checker = UserRecordSmartOutput.builder()
                                    .id(c.getId())
                                    .name(c.getPrenom() != null ? c.getPrenom() + " " + c.getNom() : c.getNom())
                                    .image(c.getPhotoProfile())
                                    .status(c.isActif())
                                    .build();
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        return MakerCheckerOutput.builder()
                .id(entity.getId())
                .entityName(entity.getEntityName())
                .entityPk(entity.getEntityPk())
                .maker(maker)
                .checker(checker)
                .status(entity.getStatus())
                .payload(entity.getPayload())
                .notes(entity.getNotes())
                .createdAt(entity.getCreatedAt())
                .decidedAt(entity.getDecidedAt())
                .expiredAt(entity.getExpiredAt())
                .checkerOperationType(entity.getCheckerOperationType())
                .doublonSignale(com.sodepa.erp.workflow.presentation.responses.DoublonSignaleResponse.depuis(entity))
                .build();
    }

    private void checkerMakerChecker(MakerCheckerRequestEntity makerCheckerRequest, String maker_Id, String checker_Id) {
        try {
            String payloadJson = objectMapper.writeValueAsString(makerCheckerRequest);
            MakerCheckerMessageInput msg = MakerCheckerMessageInput.builder()
                    .id(UUID.randomUUID())
                    .entityName(makerCheckerRequest.getEntityName().name())
                    .entityPk(makerCheckerRequest.getEntityPk())
                    .payload(payloadJson)
                    .timestamp(java.time.LocalDateTime.now())
                    .maker_id(maker_Id)
                    .checker_id(checker_Id)
                    .build();
            auditEventPublisher.publishMakerChecker(msg);
        } catch (JsonProcessingException e) {
            log.warn("Echec de serialisation du payload MakerChecker pour ClickHouse : {}", e.getMessage());
        } catch (Exception e) {
            log.warn("Echec de publication de l'evenement MakerChecker vers RabbitMQ : {}", e.getMessage());
        }
    }

    private void publishMakerCheckerEvent(MakerCheckerRequestEntity makerCheckerRequest, String maker_Id, String checker_Id) {
        java.util.concurrent.CompletableFuture.runAsync(() -> {
            checkerMakerChecker(makerCheckerRequest, maker_Id, checker_Id);
        });
    }

}
