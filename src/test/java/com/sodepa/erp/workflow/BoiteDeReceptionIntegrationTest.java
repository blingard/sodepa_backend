package com.sodepa.erp.workflow;

import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowInstanceEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowTaskEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowTacheRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Boîte de réception paginée ({@code GET /workflows/taches/my-tasks}) : les
 * filtres (domaine, recherche, retard) sont appliqués par la base, si bien que
 * le total de la page et la synthèse portent sur le même périmètre.
 */
class BoiteDeReceptionIntegrationTest extends PostgresIntegrationTest {

    private static final Instant MAINTENANT = Instant.parse("2026-12-13T09:00:00Z");
    /** Liste de postes jamais vide, comme le fait le service quand la personne n'en occupe aucun. */
    private static final Set<UUID> AUCUN_POSTE = Set.of(new UUID(0, 0));

    @Autowired
    private WorkflowTacheRepository taches;
    @Autowired
    private EntityManager em;

    private UtilisateurEntity moi;
    private UtilisateurEntity demandeur;

    @BeforeEach
    void preparer() {
        moi = utilisateur("v.ngono", "Ngono", "Valérie");
        demandeur = utilisateur("d.wetjeng", "Wetjeng", "Désiré");

        WorkflowDefinitionEntity budget = circuit("WF-T-BUDGET", "Engagement budgétaire", WorkflowDomaine.BUDGET);
        WorkflowDefinitionEntity compta = circuit("WF-T-COMPTA", "Écriture comptable", WorkflowDomaine.COMPTABILITE);

        // 3 tâches budget (dont 1 en retard), 2 tâches comptables, 1 tâche d'un autre valideur.
        tache(budget, "ENG-001", moi, MAINTENANT.plus(2, ChronoUnit.DAYS), 1);
        tache(budget, "ENG-002", moi, MAINTENANT.minus(1, ChronoUnit.DAYS), 2);
        tache(budget, "ENG-003", moi, null, 3);
        tache(compta, "ECR-001", moi, MAINTENANT.plus(5, ChronoUnit.DAYS), 4);
        tache(compta, "ECR-002", moi, null, 5);
        tache(compta, "ECR-999", demandeur, null, 6);
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("Une page ne rend que sa part, et son total compte toutes les tâches de la personne")
    void paginationEtTotal() {
        Page<WorkflowTaskEntity> page = boite(true, null, "%", false, PageRequest.of(0, 2, Sort.by(Sort.Direction.DESC, "dateCreation")));

        assertThat(page.getContent()).hasSize(2);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
        assertThat(page.getContent()).extracting(t -> t.getWorkflowInstance().getEntityId())
                .containsExactly("ECR-002", "ECR-001");
    }

    @Test
    @DisplayName("Le filtre par domaine porte sur le domaine du circuit")
    void filtreDomaine() {
        Page<WorkflowTaskEntity> page = boite(false, WorkflowDomaine.BUDGET, "%", false, PageRequest.of(0, 20));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).allMatch(t ->
                t.getWorkflowInstance().getWorkflowDefinition().getDomaine() == WorkflowDomaine.BUDGET);
    }

    @Test
    @DisplayName("La recherche couvre l'intitulé du circuit, le dossier et le demandeur, sans tenir compte de la casse")
    void recherche() {
        assertThat(boite(true, null, "%écriture%", false, PageRequest.of(0, 20)).getTotalElements()).isEqualTo(2);
        assertThat(boite(true, null, "%eng-002%", false, PageRequest.of(0, 20)).getTotalElements()).isEqualTo(1);
        assertThat(boite(true, null, "%wetjeng%", false, PageRequest.of(0, 20)).getTotalElements()).isEqualTo(5);
        assertThat(boite(true, null, "%introuvable%", false, PageRequest.of(0, 20)).getTotalElements()).isZero();
    }

    @Test
    @DisplayName("Le filtre « en retard » ne garde que les échéances passées")
    void filtreEnRetard() {
        Page<WorkflowTaskEntity> page = boite(true, null, "%", true, PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(t -> t.getWorkflowInstance().getEntityId()).containsExactly("ENG-002");
    }

    @Test
    @DisplayName("La synthèse compte par domaine, avec les retards, sur le même périmètre que la liste")
    void synthese() {
        List<Object[]> lignes = taches.syntheseBoiteDeReception(moi.getId(), AUCUN_POSTE, StatutWorkflowTache.PENDING, MAINTENANT);

        assertThat(lignes).hasSize(2);
        for (Object[] ligne : lignes) {
            if (ligne[0] == WorkflowDomaine.BUDGET) {
                assertThat(((Number) ligne[1]).longValue()).isEqualTo(3);
                assertThat(((Number) ligne[2]).longValue()).isEqualTo(1);
            } else {
                assertThat(ligne[0]).isEqualTo(WorkflowDomaine.COMPTABILITE);
                assertThat(((Number) ligne[1]).longValue()).isEqualTo(2);
                assertThat(((Number) ligne[2]).longValue()).isZero();
            }
        }
    }

    @Test
    @DisplayName("La tâche en attente d'un dossier suspendu quitte la boîte jusqu'à la reprise")
    void dossierSuspendu() {
        WorkflowTaskEntity tache = boite(true, null, "%eng-001%", false, PageRequest.of(0, 20)).getContent().getFirst();
        WorkflowInstanceEntity instance = em.find(WorkflowInstanceEntity.class, tache.getWorkflowInstance().getId());
        instance.setStatut(StatutWorkflowInstance.SUSPENDU);
        em.flush();
        em.clear();

        assertThat(boite(true, null, "%", false, PageRequest.of(0, 20)).getTotalElements()).isEqualTo(4);
        assertThat(boite(true, null, "%eng-001%", false, PageRequest.of(0, 20)).getTotalElements()).isZero();
        assertThat(taches.syntheseBoiteDeReception(moi.getId(), AUCUN_POSTE, StatutWorkflowTache.PENDING, MAINTENANT)
                .stream().mapToLong(l -> ((Number) l[1]).longValue()).sum()).isEqualTo(4);
    }

    @Test
    @DisplayName("Le motif de recherche échappe les jokers saisis")
    void motifRecherche() {
        assertThat(WorkflowServiceMotif.motif(null)).isEqualTo("%");
        assertThat(WorkflowServiceMotif.motif("  ")).isEqualTo("%");
        assertThat(WorkflowServiceMotif.motif(" ENG ")).isEqualTo("%eng%");
        assertThat(WorkflowServiceMotif.motif("50%_x")).isEqualTo("%50\\%\\_x%");
        assertThat(boite(true, null, WorkflowServiceMotif.motif("ENG_00"), false, PageRequest.of(0, 20)).getTotalElements())
                .isZero();
    }

    private Page<WorkflowTaskEntity> boite(boolean tous, WorkflowDomaine domaine, String recherche, boolean enRetard,
                                           PageRequest page) {
        return taches.findBoiteDeReception(moi.getId(), AUCUN_POSTE, StatutWorkflowTache.PENDING, tous,
                domaine != null ? domaine : WorkflowDomaine.GOUVERNANCE, recherche, enRetard, MAINTENANT, page);
    }

    private UtilisateurEntity utilisateur(String username, String nom, String prenom) {
        UtilisateurEntity u = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username).nom(nom).prenom(prenom)
                .email(username + "@sodepa.cm").iam(UUID.randomUUID()).actif(true).natureCompte(NatureCompte.HORS_EMPLOYE)
                .build();
        em.persist(u);
        return u;
    }

    private WorkflowDefinitionEntity circuit(String code, String intitule, WorkflowDomaine domaine) {
        WorkflowDefinitionEntity d = WorkflowDefinitionEntity.builder().id(UUID.randomUUID()).code(code).intitule(intitule)
                .domaine(domaine).dateCreation(MAINTENANT).build();
        em.persist(d);
        return d;
    }

    private void tache(WorkflowDefinitionEntity circuit, String dossier, UtilisateurEntity valideur, Instant echeance,
                       int ordreCreation) {
        WorkflowEtapeDefinitionEntity etape = WorkflowEtapeDefinitionEntity.builder().id(UUID.randomUUID())
                .workflowDefinition(circuit).ordre(1).codeEtape("VISA-" + dossier).intitule("Visa du chef de service")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .strategieAssignation(StrategieAssignation.RESPONSABLE_STRUCTURE).build();
        em.persist(etape);
        WorkflowInstanceEntity instance = WorkflowInstanceEntity.builder().id(UUID.randomUUID())
                .workflowDefinition(circuit).entityName("TEST").entityId(dossier).initiateur(demandeur)
                .dateInitiation(MAINTENANT).build();
        em.persist(instance);
        em.persist(WorkflowTaskEntity.builder().id(UUID.randomUUID()).workflowInstance(instance).etapeDefinition(etape)
                .assigneUser(valideur).statut(StatutWorkflowTache.PENDING).dateEcheance(echeance)
                .dateCreation(MAINTENANT.minus(10 - ordreCreation, ChronoUnit.HOURS)).build());
    }

    /** Raccourci vers le motif de recherche du service. */
    private static final class WorkflowServiceMotif {
        static String motif(String recherche) {
            return WorkflowService.motifRecherche(recherche);
        }
    }
}
