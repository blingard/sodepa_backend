package com.sodepa.erp.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.circuit.LignesImputablesReferencesCircuit;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MakerCheckerMapper;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.ControleDerniereEtapeCircuit;
import com.sodepa.erp.workflow.application.DesignationValideur;
import com.sodepa.erp.workflow.application.SupervisionInstancesService;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowSnapshotMerger;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit;
import com.sodepa.erp.workflow.application.creation.OperationsEnAttente;
import com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit;
import com.sodepa.erp.workflow.application.handler.DefaultWorkflowEntityHandler;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandlerRegistry;
import com.sodepa.erp.workflow.infrastructure.entities.ActionWorkflowAudit;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDecision;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowMetierEntity;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.TraitTaskWorkflowRequest;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.SyntheseInstancesResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse.EtatEtape;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResumeResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowTacheResponse;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Cycle de vie complet d'un circuit de validation, sur un vrai PostgreSQL et
 * avec le vrai moteur : création à l'état de brouillon, configuration des
 * étapes et des valideurs, mise à jour, duplication, activation, puis
 * exécution d'une instance d'essai jusqu'à sa clôture, avec une suspension et
 * une reprise en chemin.
 *
 * <p>Sont doublés ce qui sort de la base : la session (personne connectée et
 * ses permissions), le calcul des droits des valideurs, l'état ClickHouse, les
 * notifications et le stockage.</p>
 */
@Import({
        CycleDeVieCircuitIntegrationTest.Jackson.class,
        WorkflowService.class,
        SupervisionInstancesService.class,
        WorkflowSnapshotMerger.class,
        ControleDerniereEtapeCircuit.class,
        DesignationValideur.class,
        PostesOccupes.class,
        WorkflowEntityHandlerRegistry.class,
        DefaultWorkflowEntityHandler.class,
        CatalogueEntitesCircuit.class,
        ReglesEntiteCircuit.class,
        OperationsEnAttente.class,
        com.sodepa.erp.workflow.application.creation.ControleCreation.class,
})
class CycleDeVieCircuitIntegrationTest extends PostgresIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Jackson {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        LocalValidatorFactoryBean validator() {
            return new LocalValidatorFactoryBean();
        }
    }

    @MockitoBean
    private UtilsService utilsService;
    @MockitoBean
    private UserManagementEnginePort droits;
    @MockitoBean
    private WorkflowStateService etats;
    @MockitoBean
    private ClickHouseManager clickHouse;
    @MockitoBean
    private NotificationService notifications;
    @MockitoBean
    private MinioService minio;
    @MockitoBean
    private AuditEventPublisher auditEvents;
    @MockitoBean
    private MakerCheckerMapper makerCheckerMapper;

    @Autowired
    private WorkflowService workflows;
    @Autowired
    private SupervisionInstancesService supervision;
    @Autowired
    private EntityManager em;

    private UtilisateurEntity administrateur;
    private UtilisateurEntity demandeur;
    private UtilisateurEntity chefDeService;
    private UtilisateurEntity directeur;

    /** Personne connectée et ses permissions, lues par le moteur à chaque appel. */
    private UtilisateurEntity connecte;
    private Set<Permissions> permissions;

    @BeforeEach
    void preparer() {
        administrateur = compte("admin_checker", "Checker", "Admin");
        demandeur = compte("d.wetjeng", "Wetjeng", "Désiré");
        chefDeService = compte("v.ngono", "Ngono", "Valérie");
        directeur = compte("p.essomba", "Essomba", "Paul");
        em.flush();

        // Tout valideur détient la décision : le circuit n'est pas bloqué par ses droits.
        when(droits.resolveEffectivePermissions(any())).thenReturn(EnumSet.of(Permissions.WORKFLOW_DECISION));
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData(connecte.getUsername(), connecte.getNom(),
                connecte.getId().toString(), Set.of(), connecte.getEmail(), permissions, "session", "jwt", "iam", Set.of()));
        when(utilsService.getCurrentUserIdOrNull()).thenAnswer(i -> connecte.getId());
        // La permission se vérifie pour de vrai, d'après celles de la personne connectée.
        doAnswer(i -> {
            Permissions requise = i.getArgument(0);
            if (!permissions.contains(requise)) {
                throw new AccesRefuseException("Permission manquante : " + requise);
            }
            return null;
        }).when(utilsService).hasPermission(any());

        connecter(administrateur, EnumSet.allOf(Permissions.class));
    }

    @Test
    @DisplayName("Un circuit se crée en brouillon, se configure, se met à jour, se duplique et s'active")
    void cycleDeVieDuCircuit() {
        // Création : brouillon, deux étapes, chacune avec son valideur.
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(nouveauCircuit("Note de frais — essai", false));
        assertThat(circuit.getCode()).startsWith("WFD");
        assertThat(circuit.isActif()).isFalse();
        assertThat(circuit.getVersion()).isEqualTo(1);
        assertThat(circuit.getEtapes()).extracting(WorkflowDefinitionResponse.WorkflowEtapeResponse::getIntitule)
                .containsExactly("Visa du chef de service", "Accord du directeur");
        assertThat(circuit.getEtapes().get(0).getActeurs()).singleElement()
                .satisfies(a -> assertThat(a.getUtilisateurId()).isEqualTo(chefDeService.getId()));

        // Mise à jour sans dossier : même circuit, une étape de plus, l'étape désactivée le reste.
        ModifierWorkflowDefinitionRequest modification = ModifierWorkflowDefinitionRequest.builder()
                .intitule("Note de frais")
                .description("Remboursement des frais de mission")
                .domaine(WorkflowDomaine.FINANCE)
                .etapes(List.of(
                        etape(1, "Visa du chef de service", chefDeService, true),
                        etape(2, "Contrôle budgétaire", directeur, false),
                        etape(3, "Accord du directeur", directeur, true)))
                .build();
        WorkflowDefinitionResponse modifie = workflows.modifierDefinition(circuit.getId(), modification);
        assertThat(modifie.getId()).isEqualTo(circuit.getId());
        assertThat(modifie.getIntitule()).isEqualTo("Note de frais");
        assertThat(modifie.getVersion()).isEqualTo(2);
        assertThat(modifie.getEtapes()).extracting(WorkflowDefinitionResponse.WorkflowEtapeResponse::isActif)
                .containsExactly(true, false, true);

        // Duplication : nouveau code, brouillon, mêmes étapes et mêmes états.
        WorkflowDefinitionResponse copie = workflows.dupliquerDefinition(circuit.getId(), null);
        assertThat(copie.getId()).isNotEqualTo(circuit.getId());
        assertThat(copie.getCode()).isNotEqualTo(circuit.getCode());
        assertThat(copie.getIntitule()).isEqualTo("Note de frais (copie)");
        assertThat(copie.isActif()).isFalse();
        assertThat(copie.getVersion()).isEqualTo(1);
        assertThat(copie.getEtapes()).extracting(WorkflowDefinitionResponse.WorkflowEtapeResponse::isActif)
                .containsExactly(true, false, true);
        assertThat(copie.getEtapes().get(2).getActeurs()).singleElement()
                .satisfies(a -> assertThat(a.getUtilisateurId()).isEqualTo(directeur.getId()));

        // Activation, puis liste filtrée et compteurs.
        assertThat(workflows.changerStatutDefinition(circuit.getId(), true).isActif()).isTrue();
        em.flush();
        Page<WorkflowDefinitionResponse> notes = workflows.listerPageDefinitions(PageRequest.of(0, 20), null, null,
                "NOTE DE FRAIS", false);
        assertThat(notes.getContent()).extracting(WorkflowDefinitionResponse::getId)
                .containsExactlyInAnyOrder(circuit.getId(), copie.getId());
        assertThat(workflows.listerPageDefinitions(PageRequest.of(0, 20), true, WorkflowDomaine.FINANCE, "note", false)
                .getContent()).extracting(WorkflowDefinitionResponse::getId).containsExactly(circuit.getId());
        assertThat(workflows.getSyntheseDefinitions().actifs()).isGreaterThanOrEqualTo(1);

        // Désactivation : le circuit cesse de recevoir des demandes.
        assertThat(workflows.changerStatutDefinition(circuit.getId(), false).isActif()).isFalse();
    }

    @Test
    @DisplayName("Activer exige un valideur par étape, et un seul circuit actif par opération et par unité")
    void reglesDActivation() {
        CreerWorkflowDefinitionRequest sansValideur = nouveauCircuit("Circuit incomplet", false);
        sansValideur.getEtapes().get(1).setActeurs(List.of());
        WorkflowDefinitionResponse incomplet = workflows.creerDefinition(sansValideur);
        assertThatThrownBy(() -> workflows.changerStatutDefinition(incomplet.getId(), true))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("Accord du directeur");

        WorkflowMetierEntity metier = WorkflowMetierEntity.builder().id(UUID.randomUUID()).code("METIER_TEST_FRAIS")
                .title("Frais de mission").domain(WorkflowDomaine.FINANCE).createdAt(Instant.now()).build();
        em.persist(metier);
        CreerWorkflowDefinitionRequest premier = nouveauCircuit("Frais — circuit A", true);
        premier.setMetierId(metier.getId());
        workflows.creerDefinition(premier);
        CreerWorkflowDefinitionRequest second = nouveauCircuit("Frais — circuit B", false);
        second.setMetierId(metier.getId());
        WorkflowDefinitionResponse circuitB = workflows.creerDefinition(second);

        assertThatThrownBy(() -> workflows.changerStatutDefinition(circuitB.getId(), true))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("Frais — circuit A");
    }

    @Test
    @DisplayName("Chaque action sur un circuit exige sa propre permission")
    void permissionsPrecises() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(nouveauCircuit("Circuit protégé", false));

        connecter(administrateur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_LIRE, Permissions.WORKFLOW_CIRCUIT_CREER));
        assertThat(workflows.getDefinition(circuit.getId()).getIntitule()).isEqualTo("Circuit protégé");
        // Créer ne donne pas le droit de mettre en service.
        assertThatThrownBy(() -> workflows.creerDefinition(nouveauCircuit("Mis en service d'emblée", true)))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> workflows.changerStatutDefinition(circuit.getId(), true))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> workflows.dupliquerDefinition(circuit.getId(), null))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> workflows.demarrerEssai(circuit.getId()))
                .isInstanceOf(AccesRefuseException.class);
        assertThatThrownBy(() -> supervision.suspendre(UUID.randomUUID(), "motif"))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Une instance d'essai va de la première étape à la clôture, suspendue puis reprise en chemin")
    void executionDUneInstance() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(nouveauCircuit("Ordre de mission", true));

        // Le demandeur lance l'essai : la première tâche arrive chez le chef de service.
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_TESTER, Permissions.WORKFLOW_DECISION));
        WorkflowInstanceResponse essai = workflows.demarrerEssai(circuit.getId());
        assertThat(essai.isEssai()).isTrue();
        assertThat(essai.getStatut()).isEqualTo(StatutWorkflowInstance.EN_COURS);
        assertThat(essai.getEtapes()).extracting(WorkflowInstanceResponse.EtapeInstance::etat)
                .containsExactly(EtatEtape.EN_COURS, EtatEtape.A_VENIR);
        assertThat(essai.getEtapes().get(0).valideurs()).containsExactly("Valérie Ngono");
        UUID instanceId = essai.getId();

        // Le demandeur ne décide pas sa propre demande (quatre yeux).
        UUID premiereTache = tacheEnAttente(instanceId).getId();
        assertThatThrownBy(() -> decider(premiereTache, WorkflowDecision.APPROUVED, null))
                .isInstanceOf(AccesRefuseException.class);

        // Le chef de service approuve : la tâche passe au directeur.
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(premiereTache, WorkflowDecision.APPROUVED, "Conforme");
        em.flush();

        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowInstanceResponse apresVisa = workflows.getInstanceById(instanceId);
        assertThat(apresVisa.getEtapeCouranteIntitule()).isEqualTo("Accord du directeur");
        assertThat(apresVisa.getEtapes()).extracting(WorkflowInstanceResponse.EtapeInstance::etat)
                .containsExactly(EtatEtape.VALIDEE, EtatEtape.EN_COURS);
        // L'administrateur détient la substitution : il pourrait décider à la place du directeur.
        assertThat(apresVisa.getTaches()).filteredOn(t -> t.getStatut() == StatutWorkflowTache.PENDING)
                .singleElement().satisfies(t -> assertThat(t.getPeutDecider()).isTrue());

        // Supervision : l'essai n'apparaît qu'à la demande, avec son avancement.
        assertThat(supervision.lister(filtre(false, null), PageRequest.of(0, 20)).getContent())
                .extracting(WorkflowInstanceResumeResponse::id).doesNotContain(instanceId);
        WorkflowInstanceResumeResponse ligne = supervision.lister(filtre(true, "ordre de mission"), PageRequest.of(0, 20))
                .getContent().stream().filter(l -> l.id().equals(instanceId)).findFirst().orElseThrow();
        assertThat(ligne.etapeCourantePosition()).isEqualTo(2);
        assertThat(ligne.nombreEtapes()).isEqualTo(2);
        assertThat(ligne.enAttenteDe()).containsExactly("Paul Essomba");

        // Suspension : plus de décision, jusqu'à la reprise.
        assertThatThrownBy(() -> supervision.suspendre(instanceId, " "))
                .isInstanceOf(com.sodepa.erp.share.erreurs.RequeteInvalideException.class);
        WorkflowInstanceResponse suspendue = supervision.suspendre(instanceId, "Pièce justificative manquante");
        assertThat(suspendue.getStatut()).isEqualTo(StatutWorkflowInstance.SUSPENDU);
        assertThat(suspendue.getEtapes().get(1).etat()).isEqualTo(EtatEtape.EN_PAUSE);
        em.flush();

        UUID secondeTache = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThatThrownBy(() -> decider(secondeTache, WorkflowDecision.APPROUVED, null))
                .isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("suspendu");

        connecter(administrateur, EnumSet.allOf(Permissions.class));
        assertThat(supervision.reprendre(instanceId, null).getStatut()).isEqualTo(StatutWorkflowInstance.EN_COURS);
        em.flush();

        // Le directeur approuve : le circuit est approuvé et clos, sans objet métier à appliquer.
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(secondeTache, WorkflowDecision.APPROUVED, "Accordé");
        em.flush();

        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowInstanceResponse close = workflows.getInstanceById(instanceId);
        assertThat(close.getStatut()).isEqualTo(StatutWorkflowInstance.APPROUVE);
        assertThat(close.getDateCloture()).isNotNull();
        assertThat(close.getEtapes()).extracting(WorkflowInstanceResponse.EtapeInstance::etat)
                .containsExactly(EtatEtape.VALIDEE, EtatEtape.VALIDEE);
        assertThat(close.getHistorique()).extracting(WorkflowInstanceResponse.EvenementInstance::action)
                .contains(ActionWorkflowAudit.INITIATION, ActionWorkflowAudit.SUSPENSION, ActionWorkflowAudit.REPRISE,
                        ActionWorkflowAudit.CLOTURE);
        assertThat(close.getHistorique()).filteredOn(e -> e.action() == ActionWorkflowAudit.SUSPENSION)
                .singleElement().satisfies(e -> {
                    assertThat(e.acteurNom()).isEqualTo("Admin Checker");
                    assertThat(e.commentaire()).contains("Pièce justificative manquante");
                });

        SyntheseInstancesResponse compteurs = supervision.synthese(true);
        assertThat(compteurs.parStatut().get(StatutWorkflowInstance.APPROUVE)).isGreaterThanOrEqualTo(1);
        assertThat(compteurs.parStatut()).containsKeys(StatutWorkflowInstance.values());
    }

    @Test
    @DisplayName("Modifier les étapes d'un circuit déjà suivi ouvre une nouvelle version ; l'ancienne garde ses dossiers")
    void nouvelleVersionSiDossiers() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(nouveauCircuit("Demande d'achat", true));
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_TESTER));
        UUID instanceId = workflows.demarrerEssai(circuit.getId()).getId();
        em.flush();

        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowDefinitionResponse version2 = workflows.modifierDefinition(circuit.getId(),
                ModifierWorkflowDefinitionRequest.builder()
                        .intitule("Demande d'achat")
                        .domaine(WorkflowDomaine.FINANCE)
                        .etapes(List.of(etape(1, "Visa unique", chefDeService, true)))
                        .build());
        em.flush();

        assertThat(version2.getId()).isNotEqualTo(circuit.getId());
        assertThat(version2.getCodeCircuit()).isEqualTo(circuit.getCode());
        assertThat(version2.isActif()).isTrue();
        assertThat(workflows.getDefinition(circuit.getId()).isArchive()).isTrue();
        assertThat(workflows.getInstanceById(instanceId).getDefinitionId()).isEqualTo(circuit.getId());
        assertThat(workflows.listerPageDefinitions(PageRequest.of(0, 20), null, null, "demande d'achat", false)
                .getContent()).extracting(WorkflowDefinitionResponse::getId).containsExactly(version2.getId());
        // Le filtre par circuit retient les dossiers de toutes ses versions.
        assertThat(supervision.lister(new SupervisionInstancesService.Filtre(null, null, version2.getId(), null, null,
                null, true), PageRequest.of(0, 20)).getContent()).extracting(WorkflowInstanceResumeResponse::id)
                .containsExactly(instanceId);
    }

    @Test
    @DisplayName("Le circuit semé d'un besoin fait choisir la ligne budgétaire, sans l'imposer ni ressaisir l'imputation")
    void circuitDUnBesoin() {
        // Aucun poste n'est semé ici : le circuit est créé, puis son démarrage refusé faute de valideur.
        assertThatThrownBy(() -> workflows.demarrerWorkflowPourEntite("EXPRESSION_BESOIN", UUID.randomUUID().toString(),
                Map.of(), null)).isInstanceOf(ConflitMetierException.class);
        UUID circuit = em.createQuery(
                "select d.id from WorkflowDefinitionEntity d where d.code = 'WF-EXPRESSION_BESOIN'", UUID.class)
                .getSingleResult();

        ligneChoisieDansLaListe(circuit);

        // Une base semée avant porte l'ancien texte libre : le changelog 87.0 la met au même état.
        em.flush();
        em.createNativeQuery("update workflows_etapes_acteurs_definitions set mode_action_validation = 'SET_ATTRIBUTE',"
                + " donnees_json = cast('{\"montantEstimeTotal\": \"number\", \"ligneBudgetaireImputation\": \"string\"}' as jsonb)"
                + " where donnees_json is not null").executeUpdate();
        assertThat(em.createNativeQuery(sqlDuChangeSet("87.0-06-circuit-besoin-ligne-choisie")).executeUpdate()).isEqualTo(1);
        em.clear();
        ligneChoisieDansLaListe(circuit);
    }

    private void ligneChoisieDansLaListe(UUID circuit) {
        // Deux valideurs agissent en parallèle à cette étape, et la base les rend dans un ordre quelconque.
        var controle = workflows.getDefinition(circuit).getEtapes().getFirst().getActeurs().stream()
                .filter(a -> "POSTE_CHEF_BUDGET".equals(a.getValeurAssignation())).findFirst().orElseThrow();
        assertThat(controle.getModeActionValidation()).isEqualTo("OPTIONAL_FILE_OR_ATTRIBUTE");
        assertThat(controle.getFields()).containsOnlyKeys("ligneBudgetaireId");
        assertThat(controle.getFields().get("ligneBudgetaireId")).asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsEntry("type", "REFERENCE")
                .containsEntry("reference", LignesImputablesReferencesCircuit.TYPE);
    }

    /** Liquibase saute ce changeSet dans la tranche de test : la table du moteur n'y naît qu'après lui, par Hibernate. */
    @SuppressWarnings("unchecked")
    private String sqlDuChangeSet(String id) {
        try (var flux = getClass().getResourceAsStream("/db/changelog/db-changelog-87.0.yaml")) {
            Map<String, List<Map<String, Map<String, Object>>>> journal = new Yaml().load(flux);
            var changeSet = journal.get("databaseChangeLog").stream().map(c -> c.get("changeSet"))
                    .filter(c -> c != null && id.equals(c.get("id"))).findFirst().orElseThrow();
            return ((List<Map<String, Map<String, String>>>) changeSet.get("changes")).getFirst().get("sql").get("sql");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    @DisplayName("Une étape qui impose de renseigner un champ le décrit au valideur et refuse une approbation incomplète")
    void champsImposesAuValideur() {
        CreerWorkflowDefinitionRequest demande = nouveauCircuit("Avance sur frais", true);
        CreerEtapeDefinitionRequest visa = demande.getEtapes().get(0);
        visa.setModeActionValidation(ValidationStepActionMode.SET_ATTRIBUTE);
        visa.getActeurs().get(0).setFields(new java.util.LinkedHashMap<>(Map.of(
                "montantAccorde", Map.of("type", "NOMBRE", "libelle", "Montant accordé"))));
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(demande);

        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_TESTER));
        UUID instanceId = workflows.demarrerEssai(circuit.getId()).getId();
        em.flush();

        WorkflowTacheResponse tache = tacheEnAttente(instanceId);
        // Le demandeur affiché est l'auteur de la demande, pas le valideur.
        assertThat(tache.getInitiateurNom()).isEqualTo("Désiré Wetjeng");
        assertThat(tache.getEtapeOrdre()).isEqualTo(1);
        assertThat(tache.getTotalEtapesActives()).isEqualTo(2);
        assertThat(tache.getModificationObligatoire()).isTrue();
        assertThat(tache.getFichierObligatoire()).isFalse();
        assertThat(tache.getFichierPermis()).isFalse();
        assertThat(tache.getChampsModifiables()).singleElement().satisfies(champ -> {
            assertThat(champ.cle()).isEqualTo("montantAccorde");
            assertThat(champ.libelle()).isEqualTo("Montant accordé");
            assertThat(champ.type()).isEqualTo(ChampModifiableResponse.TypeChamp.NOMBRE);
            assertThat(champ.obligatoire()).isTrue();
        });

        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThatThrownBy(() -> decider(tache.getId(), WorkflowDecision.APPROUVED, null, null))
                .isInstanceOf(RequeteInvalideException.class).hasMessageContaining("Montant accordé");
        assertThatThrownBy(() -> decider(tache.getId(), WorkflowDecision.APPROUVED, null,
                Map.of("montantAccorde", "beaucoup")))
                .isInstanceOf(RequeteInvalideException.class).hasMessageContaining("nombre attendu");
        assertThatThrownBy(() -> decider(tache.getId(), WorkflowDecision.APPROUVED, null, Map.of("objet", "Autre")))
                .isInstanceOf(RequeteInvalideException.class).hasMessageContaining("objet");
        // Rejeter ne demande pas les champs, mais un motif.
        assertThatThrownBy(() -> decider(tache.getId(), WorkflowDecision.REJETE, " ", null))
                .isInstanceOf(RequeteInvalideException.class);

        decider(tache.getId(), WorkflowDecision.APPROUVED, "Montant revu", Map.of("montantAccorde", 150000));
        em.flush();
        assertThat(tacheEnAttente(instanceId).getEtapeIntitule()).isEqualTo("Accord du directeur");
    }

    private void decider(UUID tache, WorkflowDecision decision, String commentaire, Map<String, Object> champs) {
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(tache).decision(decision)
                .commentaire(commentaire).champsModifiesJson(champs).build());
    }

    private void decider(UUID tache, WorkflowDecision decision, String commentaire) {
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(tache).decision(decision)
                .commentaire(commentaire).build());
    }

    private WorkflowTacheResponse tacheEnAttente(UUID instanceId) {
        UtilisateurEntity avant = connecte;
        Set<Permissions> permissionsAvant = permissions;
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowTacheResponse tache = workflows.getInstanceById(instanceId).getTaches().stream()
                .filter(t -> t.getStatut() == StatutWorkflowTache.PENDING).findFirst().orElseThrow();
        connecter(avant, permissionsAvant);
        return tache;
    }

    private static SupervisionInstancesService.Filtre filtre(boolean avecEssais, String recherche) {
        return new SupervisionInstancesService.Filtre(null, null, null, recherche, null, null, avecEssais);
    }

    private void connecter(UtilisateurEntity compte, Set<Permissions> sesPermissions) {
        connecte = compte;
        permissions = sesPermissions;
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(compte.getUsername(), "n/a", List.of()));
    }

    private CreerWorkflowDefinitionRequest nouveauCircuit(String intitule, boolean actif) {
        return CreerWorkflowDefinitionRequest.builder()
                .intitule(intitule)
                .domaine(WorkflowDomaine.FINANCE)
                .actif(actif)
                .etapes(new java.util.ArrayList<>(List.of(
                        etape(1, "Visa du chef de service", chefDeService, true),
                        etape(2, "Accord du directeur", directeur, true))))
                .build();
    }

    private static CreerEtapeDefinitionRequest etape(int ordre, String intitule, UtilisateurEntity valideur, boolean actif) {
        return CreerEtapeDefinitionRequest.builder()
                .ordre(ordre)
                .intitule(intitule)
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                // Comme l'éditeur : la stratégie n'est donnée qu'au valideur, l'étape la reprend.
                .actif(actif)
                .acteurs(new java.util.ArrayList<>(List.of(CreerActeurDefinitionRequest.builder()
                        .intituleAction(intitule)
                        .utilisateurId(valideur.getId())
                        .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE)
                        .build())))
                .build();
    }

    private UtilisateurEntity compte(String username, String nom, String prenom) {
        UtilisateurEntity u = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username).nom(nom).prenom(prenom)
                .email(username + "@sodepa.cm").iam(UUID.randomUUID()).actif(true).natureCompte(NatureCompte.HORS_EMPLOYE)
                .build();
        em.persist(u);
        return u;
    }
}
