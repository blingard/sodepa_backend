package com.sodepa.erp.workflow.application;

import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.infrastructure.entities.ActionWorkflowAudit;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowHistoriqueAuditEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowEtapeDefinitionRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowHistoriqueAuditRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowInstanceRepository;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowTacheRepository;
import com.sodepa.erp.workflow.presentation.responses.SyntheseInstancesResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResumeResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Supervision des instances de circuit : la liste de tous les dossiers, ses
 * compteurs, et leur mise en pause.
 * <p>
 * La liste et les compteurs sont de la lecture ({@code WORKFLOW_SUPERVISION}).
 * Suspendre ou reprendre un dossier est un pouvoir distinct
 * ({@code WORKFLOW_INSTANCE_SUSPENDRE}), tracé dans son historique : tant qu'il
 * est suspendu, ses tâches quittent les boîtes de réception et aucune décision
 * n'y est prise ({@link WorkflowService#traiterTache}).
 * </p>
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SupervisionInstancesService {

    /** Fuseau des dates saisies dans les filtres (jour calendaire au Cameroun). */
    private static final ZoneId FUSEAU = ZoneId.of("Africa/Douala");
    private static final Instant TOUJOURS_AVANT = Instant.parse("1970-01-01T00:00:00Z");
    private static final Instant TOUJOURS_APRES = Instant.parse("9999-12-31T00:00:00Z");

    private final UtilsService utilsService;
    private final WorkflowService workflowService;
    private final WorkflowInstanceRepository instances;
    private final WorkflowDefinitionRepository definitions;
    private final WorkflowEtapeDefinitionRepository etapes;
    private final WorkflowTacheRepository taches;
    private final WorkflowHistoriqueAuditRepository historique;

    /**
     * Filtres de la supervision ; tout champ absent laisse passer.
     *
     * @param definitionId circuit : toutes ses versions sont retenues
     * @param du           premier jour d'initiation, inclus
     * @param au           dernier jour d'initiation, inclus
     * @param avecEssais   inclure les instances d'essai des circuits
     */
    public record Filtre(StatutWorkflowInstance statut, WorkflowDomaine domaine, UUID definitionId, String recherche,
                         LocalDate du, LocalDate au, boolean avecEssais) {
    }

    /** Une page de dossiers, filtrée par la base, avec leur avancement et les valideurs attendus. */
    @Transactional(readOnly = true)
    public Page<WorkflowInstanceResumeResponse> lister(Filtre filtre, Pageable pageable) {
        utilsService.hasPermission(Permissions.WORKFLOW_SUPERVISION);
        String codeCircuit = null;
        if (filtre.definitionId() != null) {
            codeCircuit = definitions.findById(filtre.definitionId())
                    .map(WorkflowDefinitionEntity::getCodeCircuit)
                    .orElseThrow(() -> new RessourceIntrouvableException("Circuit introuvable : " + filtre.definitionId()));
        }
        if (filtre.du() != null && filtre.au() != null && filtre.au().isBefore(filtre.du())) {
            throw new RequeteInvalideException("PERIODE_INVALIDE", "La fin de la période précède son début.");
        }
        Page<WorkflowInstanceEntity> page = instances.superviser(
                filtre.statut() == null, filtre.statut() != null ? filtre.statut() : StatutWorkflowInstance.EN_COURS,
                filtre.domaine() == null, filtre.domaine() != null ? filtre.domaine() : WorkflowDomaine.GOUVERNANCE,
                codeCircuit == null, codeCircuit != null ? codeCircuit : "",
                codeCircuit != null ? echapper(codeCircuit) + "#%" : "",
                filtre.avecEssais(),
                filtre.du() != null ? filtre.du().atStartOfDay(FUSEAU).toInstant() : TOUJOURS_AVANT,
                filtre.au() != null ? filtre.au().plusDays(1).atStartOfDay(FUSEAU).toInstant() : TOUJOURS_APRES,
                WorkflowService.motifRecherche(filtre.recherche()),
                pageable);
        if (page.isEmpty()) {
            return page.map(i -> null);
        }

        List<UUID> ids = page.getContent().stream().map(WorkflowInstanceEntity::getId).toList();
        Map<UUID, List<WorkflowTaskEntity>> enAttente = taches
                .findByWorkflowInstanceIdInAndStatut(ids, StatutWorkflowTache.PENDING).stream()
                .collect(Collectors.groupingBy(t -> t.getWorkflowInstance().getId()));
        Map<UUID, List<UUID>> etapesActives = etapesActivesParCircuit(page.getContent().stream()
                .map(WorkflowInstanceEntity::getWorkflowDefinition).filter(Objects::nonNull)
                .map(WorkflowDefinitionEntity::getId).collect(Collectors.toSet()));
        Instant maintenant = Instant.now();
        return page.map(instance -> resume(instance, enAttente.getOrDefault(instance.getId(), List.of()),
                etapesActives, maintenant));
    }

    /** Compteurs par statut, et dossiers en cours dont une tâche a dépassé son échéance. */
    @Transactional(readOnly = true)
    public SyntheseInstancesResponse synthese(boolean avecEssais) {
        utilsService.hasPermission(Permissions.WORKFLOW_SUPERVISION);
        Map<StatutWorkflowInstance, Long> parStatut = new EnumMap<>(StatutWorkflowInstance.class);
        for (StatutWorkflowInstance statut : StatutWorkflowInstance.values()) {
            parStatut.put(statut, 0L);
        }
        long total = 0;
        for (Object[] ligne : instances.compterParStatut(avecEssais)) {
            long nombre = ((Number) ligne[1]).longValue();
            parStatut.put((StatutWorkflowInstance) ligne[0], nombre);
            total += nombre;
        }
        return new SyntheseInstancesResponse(total, taches.compterInstancesEnRetard(Instant.now(), avecEssais), parStatut);
    }

    /**
     * Met un dossier en cours en pause : ses tâches en attente quittent les
     * boîtes de réception et ne se décident plus jusqu'à la reprise.
     *
     * @param motif raison de la suspension, exigée et versée à l'historique
     */
    @Transactional
    public WorkflowInstanceResponse suspendre(UUID instanceId, String motif) {
        utilsService.hasPermission(Permissions.WORKFLOW_INSTANCE_SUSPENDRE);
        if (motif == null || motif.isBlank()) {
            throw new RequeteInvalideException("MOTIF_OBLIGATOIRE", "Indiquez pourquoi ce dossier est suspendu.");
        }
        WorkflowInstanceEntity instance = trouver(instanceId);
        if (instance.getStatut() != StatutWorkflowInstance.EN_COURS) {
            throw new ConflitMetierException("INSTANCE_NON_EN_COURS",
                    "Seul un dossier en cours se suspend ; celui-ci est " + libelle(instance.getStatut()) + ".");
        }
        instance.setStatut(StatutWorkflowInstance.SUSPENDU);
        instances.save(instance);
        tracer(instance, ActionWorkflowAudit.SUSPENSION, "Dossier suspendu : " + motif.trim());
        log.info("[WORKFLOW-ENGINE] Instance {} suspendue", instance.getId());
        return workflowService.detailInstance(instanceId);
    }

    /** Reprend un dossier suspendu : ses tâches en attente redeviennent décidables. */
    @Transactional
    public WorkflowInstanceResponse reprendre(UUID instanceId, String motif) {
        utilsService.hasPermission(Permissions.WORKFLOW_INSTANCE_SUSPENDRE);
        WorkflowInstanceEntity instance = trouver(instanceId);
        if (instance.getStatut() != StatutWorkflowInstance.SUSPENDU) {
            throw new ConflitMetierException("INSTANCE_NON_SUSPENDUE",
                    "Seul un dossier suspendu se reprend ; celui-ci est " + libelle(instance.getStatut()) + ".");
        }
        instance.setStatut(StatutWorkflowInstance.EN_COURS);
        instances.save(instance);
        tracer(instance, ActionWorkflowAudit.REPRISE,
                motif == null || motif.isBlank() ? "Dossier repris" : "Dossier repris : " + motif.trim());
        log.info("[WORKFLOW-ENGINE] Instance {} reprise", instance.getId());
        return workflowService.detailInstance(instanceId);
    }

    private WorkflowInstanceEntity trouver(UUID instanceId) {
        return instances.findById(instanceId)
                .orElseThrow(() -> new RessourceIntrouvableException("Instance de workflow introuvable : " + instanceId));
    }

    private void tracer(WorkflowInstanceEntity instance, ActionWorkflowAudit action, String commentaire) {
        WorkflowEtapeDefinitionEntity etape = instance.getEtapeCourante();
        UUID acteur = utilsService.getCurrentUserIdOrNull();
        historique.save(WorkflowHistoriqueAuditEntity.builder()
                .id(UUID.randomUUID())
                .workflowInstance(instance)
                .etapeCode(etape != null ? etape.getCodeEtape() : "-")
                .acteurId(acteur != null ? acteur : DecisionDuMoteur.SYSTEME)
                .action(action)
                .commentaire(commentaire)
                .horodatage(Instant.now())
                .build());
        MetriquesWorkflow.action(instance.getWorkflowDefinition() != null
                ? instance.getWorkflowDefinition().getCodeCircuit() : null, action);
    }

    private Map<UUID, List<UUID>> etapesActivesParCircuit(Collection<UUID> circuits) {
        if (circuits.isEmpty()) {
            return Map.of();
        }
        Map<UUID, List<UUID>> parCircuit = new HashMap<>();
        for (WorkflowEtapeDefinitionEntity etape : etapes.findByWorkflowDefinitionIdInAndActifTrueOrderByOrdreAsc(circuits)) {
            parCircuit.computeIfAbsent(etape.getWorkflowDefinition().getId(), k -> new java.util.ArrayList<>()).add(etape.getId());
        }
        return parCircuit;
    }

    private static WorkflowInstanceResumeResponse resume(WorkflowInstanceEntity instance, List<WorkflowTaskEntity> enAttente,
                                                         Map<UUID, List<UUID>> etapesActives, Instant maintenant) {
        WorkflowDefinitionEntity circuit = instance.getWorkflowDefinition();
        List<UUID> sesEtapes = circuit != null ? etapesActives.getOrDefault(circuit.getId(), List.of()) : List.of();
        WorkflowEtapeDefinitionEntity courante = instance.getEtapeCourante();
        int position = instance.getStatut() == StatutWorkflowInstance.APPROUVE ? sesEtapes.size()
                : courante != null ? sesEtapes.indexOf(courante.getId()) + 1 : 0;
        Set<String> attendus = new java.util.LinkedHashSet<>();
        boolean enRetard = false;
        for (WorkflowTaskEntity tache : enAttente) {
            String nom = WorkflowService.nomValideur(tache);
            if (nom != null) {
                attendus.add(nom);
            }
            enRetard |= tache.getDateEcheance() != null && tache.getDateEcheance().isBefore(maintenant);
        }
        return new WorkflowInstanceResumeResponse(
                instance.getId(),
                circuit != null ? circuit.getId() : null,
                circuit != null ? circuit.getCodeCircuit() : null,
                circuit != null ? circuit.getIntitule() : null,
                circuit != null ? circuit.getVersion() : null,
                circuit != null ? circuit.getDomaine() : null,
                instance.getEntityName(),
                instance.getEntityId(),
                WorkflowService.estEssai(instance),
                nomInitiateur(instance),
                instance.getUniteOrganisationnelle() != null ? instance.getUniteOrganisationnelle().getIntitule() : null,
                instance.getStatut(),
                courante != null ? courante.getIntitule() : null,
                position,
                sesEtapes.size(),
                List.copyOf(attendus),
                enRetard && instance.getStatut() == StatutWorkflowInstance.EN_COURS,
                instance.getDateInitiation(),
                instance.getDateCloture());
    }

    private static String nomInitiateur(WorkflowInstanceEntity instance) {
        if (instance.getInitiateurEmploye() != null) {
            return (Objects.toString(instance.getInitiateurEmploye().getPrenom(), "") + " "
                    + Objects.toString(instance.getInitiateurEmploye().getNom(), "")).trim();
        }
        UtilisateurEntity compte = instance.getInitiateur();
        if (compte == null) {
            return null;
        }
        String nom = (Objects.toString(compte.getPrenom(), "") + " " + Objects.toString(compte.getNom(), "")).trim();
        return nom.isEmpty() ? compte.getUsername() : nom;
    }

    /** Échappe les jokers de {@code LIKE} d'un code de circuit (le {@code _} est fréquent dans les codes). */
    private static String echapper(String texte) {
        return texte.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String libelle(StatutWorkflowInstance statut) {
        return switch (statut) {
            case EN_COURS -> "en cours";
            case APPROUVE -> "approuvé";
            case REJETE -> "rejeté";
            case SUSPENDU -> "suspendu";
            case ANNULE -> "annulé";
        };
    }
}
