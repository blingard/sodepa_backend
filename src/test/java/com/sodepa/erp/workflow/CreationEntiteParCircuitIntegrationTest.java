package com.sodepa.erp.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MakerCheckerMapper;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.CodeJournal;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.workflow.application.ControleDerniereEtapeCircuit;
import com.sodepa.erp.workflow.application.DesignationValideur;
import com.sodepa.erp.workflow.application.SupervisionInstancesService;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.WorkflowSnapshotMerger;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import com.sodepa.erp.workflow.application.creation.CatalogueEntitesCircuit;
import com.sodepa.erp.workflow.application.creation.ContexteCreation;
import com.sodepa.erp.workflow.application.creation.CreateurEntite;
import com.sodepa.erp.workflow.application.creation.FournisseurReferences;
import com.sodepa.erp.workflow.application.creation.OperationsEnAttente;
import com.sodepa.erp.workflow.application.creation.OptionReference;
import com.sodepa.erp.workflow.application.creation.ReferenceCible;
import com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit;
import com.sodepa.erp.workflow.application.handler.DefaultWorkflowEntityHandler;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandlerRegistry;
import com.sodepa.erp.workflow.infrastructure.entities.PolitiqueValidation;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowInstance;
import com.sodepa.erp.workflow.infrastructure.entities.StatutWorkflowTache;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.ValidationStepActionMode;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDecision;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.TraitTaskWorkflowRequest;
import com.sodepa.erp.workflow.presentation.responses.ChampModifiableResponse;
import com.sodepa.erp.workflow.presentation.responses.OperationEnAttenteResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowInstanceResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowTacheResponse;
import jakarta.persistence.EntityManager;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * Création d'une entité par une étape de circuit, et modification de l'entité
 * du circuit, sur un vrai PostgreSQL avec le vrai moteur.
 *
 * <p>Un faux créateur de journaux (type « JOURNAL ») tient lieu de module : il
 * écrit un vrai {@link JournalEntity}. Un faux fournisseur de tiers sert la
 * liste avec recherche. Les cas couverts : la saisie attend la fin du circuit,
 * l'échec final, l'essai qui ne fait que simuler, le rejet qui abandonne, la
 * correction par l'initiateur, les quatre yeux, le lien imposé vers l'entité
 * du circuit, et les règles de l'éditeur.</p>
 */
@Import({
        CreationEntiteParCircuitIntegrationTest.Configuration.class,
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
        com.sodepa.erp.workflow.application.operations.CatalogueOperations.class,
})
class CreationEntiteParCircuitIntegrationTest extends PostgresIntegrationTest {

    /** Formulaire du faux créateur : un journal, rattaché ou non à un tiers. */
    public record FormulaireJournal(
            @NotNull CodeJournal code,
            @NotBlank @Size(max = 80) String intitule,
            @NotBlank String typeJournal,
            String tiersId) {
    }

    /** Écrit un vrai journal ; « IMPOSSIBLE » comme type échoue à la création seulement. */
    static class CreateurJournal implements CreateurEntite<FormulaireJournal> {
        private final EntityManager em;

        CreateurJournal(EntityManager em) {
            this.em = em;
        }

        @Override
        public String type() {
            return "JOURNAL";
        }

        @Override
        public Class<FormulaireJournal> formulaire() {
            return FormulaireJournal.class;
        }

        @Override
        public Map<String, ReferenceCible> references() {
            return Map.of("tiersId", ReferenceCible.parId("TIERS"));
        }

        @Override
        public void verifier(FormulaireJournal f) {
            if ("Interdit".equals(f.intitule())) {
                throw new ConflitMetierException("JOURNAL_INTERDIT", "Cet intitulé est interdit.");
            }
        }

        @Override
        public String creer(FormulaireJournal f, ContexteCreation contexte) {
            if ("IMPOSSIBLE".equals(f.typeJournal())) {
                throw new ConflitMetierException("JOURNAL_IMPOSSIBLE", "le module refuse ce journal.");
            }
            JournalEntity journal = JournalEntity.builder().id(UUID.randomUUID()).code(f.code())
                    .intitule(f.intitule()).typeJournal(f.typeJournal()).actif(true).build();
            em.persist(journal);
            return journal.getId().toString();
        }
    }

    static final String TIERS_CONNU = UUID.randomUUID().toString();

    static class TiersDeTest implements FournisseurReferences {
        @Override
        public String type() {
            return "TIERS";
        }

        @Override
        public List<OptionReference> rechercher(String recherche, int max) {
            return List.of(new OptionReference(TIERS_CONNU, "T001", "T001 — Ferme de Wakwa"));
        }

        @Override
        public Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle) {
            return TIERS_CONNU.equals(valeur)
                    ? Optional.of(new OptionReference(TIERS_CONNU, "T001", "T001 — Ferme de Wakwa"))
                    : Optional.empty();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Configuration {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        LocalValidatorFactoryBean validator() {
            return new LocalValidatorFactoryBean();
        }

        @Bean
        CreateurJournal createurJournal(EntityManager em) {
            return new CreateurJournal(em);
        }

        @Bean
        TiersDeTest tiersDeTest() {
            return new TiersDeTest();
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
    private EntityManager em;

    private UtilisateurEntity administrateur;
    private UtilisateurEntity demandeur;
    private UtilisateurEntity chefDeService;
    private UtilisateurEntity directeur;

    private UtilisateurEntity connecte;
    private Set<Permissions> permissions;

    @BeforeEach
    void preparer() {
        administrateur = compte("admin_checker", "Checker", "Admin");
        demandeur = compte("d.wetjeng", "Wetjeng", "Désiré");
        chefDeService = compte("v.ngono", "Ngono", "Valérie");
        directeur = compte("p.essomba", "Essomba", "Paul");
        em.flush();

        when(droits.resolveEffectivePermissions(any())).thenReturn(EnumSet.of(Permissions.WORKFLOW_DECISION));
        when(utilsService.getCurrentUserData()).thenAnswer(i -> new UserData(connecte.getUsername(), connecte.getNom(),
                connecte.getId().toString(), Set.of(), connecte.getEmail(), permissions, "session", "jwt", "iam", Set.of()));
        when(utilsService.getCurrentUserIdOrNull()).thenAnswer(i -> connecte.getId());
        doAnswer(i -> {
            Permissions requise = i.getArgument(0);
            if (!permissions.contains(requise)) {
                throw new AccesRefuseException("Permission manquante : " + requise);
            }
            return null;
        }).when(utilsService).hasPermission(any());

        connecter(administrateur, EnumSet.allOf(Permissions.class));
    }

    // ─── Exécution ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("L'entité saisie à une étape attend la fin du circuit, puis se crée à l'approbation finale")
    void creationALaFinDuCircuit() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Ouverture de journal"));
        assertThat(circuit.getEntite()).isEqualTo(CatalogueEntitesCircuit.OPERATION);
        assertThat(circuit.getEtapes().get(0).getEntiteACreer()).isEqualTo("JOURNAL");
        assertThat(circuit.getEtapes().get(0).getEntiteACreerLibelle()).isEqualTo("Journal comptable");
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "42");

        // Le valideur de l'étape voit le formulaire du type à créer.
        WorkflowTacheResponse saisie = tacheEnAttente(instanceId);
        assertThat(saisie.getEntiteACreer()).isNotNull();
        assertThat(saisie.getEntiteACreer().champs()).extracting(ChampModifiableResponse::cle)
                .containsExactly("code", "intitule", "typeJournal", "tiersId");
        assertThat(saisie.getEntiteACreer().champs()).filteredOn(c -> c.cle().equals("code")).singleElement()
                .satisfies(c -> {
                    assertThat(c.type()).isEqualTo(ChampModifiableResponse.TypeChamp.LISTE);
                    assertThat(c.obligatoire()).isTrue();
                });
        assertThat(saisie.getEntiteACreer().champs()).filteredOn(c -> c.cle().equals("tiersId")).singleElement()
                .satisfies(c -> {
                    assertThat(c.type()).isEqualTo(ChampModifiableResponse.TypeChamp.REFERENCE);
                    assertThat(c.obligatoire()).isFalse();
                    assertThat(c.verrouille()).isFalse();
                });

        // La liste avec recherche sert le valideur qui a la tâche.
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThat(workflows.rechercherReferences(saisie.getId(), "tiersId", null, "wak"))
                .singleElement().satisfies(o -> assertThat(o.valeur()).isEqualTo(TIERS_CONNU));

        decider(saisie.getId(), WorkflowDecision.APPROUVED, journal(CodeJournal.HA, "Achats Wakwa", "ACHAT", TIERS_CONNU));
        em.flush();

        // Rien n'est écrit tant que le circuit n'a pas abouti.
        assertThat(journaux(CodeJournal.HA)).isEmpty();
        WorkflowTacheResponse relecture = tacheEnAttente(instanceId);
        assertThat(relecture.getEntiteACreer()).isNull();
        assertThat(relecture.getOperationsEnAttente()).singleElement().satisfies(op -> {
            assertThat(op.statut()).isEqualTo("EN_ATTENTE");
            assertThat(op.saisiParNom()).isEqualTo("Valérie Ngono");
            assertThat(op.valeurs()).filteredOn(v -> v.cle().equals("tiersId")).singleElement()
                    .satisfies(v -> assertThat(v.affichage()).isEqualTo("T001 — Ferme de Wakwa"));
        });

        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(relecture.getId(), WorkflowDecision.APPROUVED, null);
        em.flush();
        em.clear();

        assertThat(journaux(CodeJournal.HA)).singleElement()
                .satisfies(j -> assertThat(j.getIntitule()).isEqualTo("Achats Wakwa"));
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowInstanceResponse close = workflows.getInstanceById(instanceId);
        assertThat(close.getStatut()).isEqualTo(StatutWorkflowInstance.APPROUVE);
        assertThat(close.getOperationsEnAttente()).singleElement().satisfies(op -> {
            assertThat(op.statut()).isEqualTo("EXECUTEE");
            assertThat(op.entiteId()).isEqualTo(journaux(CodeJournal.HA).get(0).getId().toString());
        });
    }

    @Test
    @DisplayName("Une saisie incomplète, inconnue ou refusée par le module est rejetée dès l'étape")
    void saisieControleeALEtape() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Journal contrôlé"));
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "43");
        UUID tache = tacheEnAttente(instanceId).getId();
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));

        Map<String, Object> sansIntitule = journal(CodeJournal.VT, " ", "VENTE", null);
        assertThatThrownBy(() -> decider(tache, WorkflowDecision.APPROUVED, sansIntitule))
                .isInstanceOf(RequeteInvalideException.class);

        Map<String, Object> inconnu = journal(CodeJournal.VT, "Ventes", "VENTE", null);
        inconnu.put("couleur", "bleu");
        assertThatThrownBy(() -> decider(tache, WorkflowDecision.APPROUVED, inconnu))
                .hasFieldOrPropertyWithValue("code", "CHAMP_INCONNU");

        Map<String, Object> mauvaisCode = journal(CodeJournal.VT, "Ventes", "VENTE", null);
        mauvaisCode.put("code", "ZZ");
        assertThatThrownBy(() -> decider(tache, WorkflowDecision.APPROUVED, mauvaisCode))
                .isInstanceOf(RequeteInvalideException.class);

        Map<String, Object> tiersInconnu = journal(CodeJournal.VT, "Ventes", "VENTE", UUID.randomUUID().toString());
        assertThatThrownBy(() -> decider(tache, WorkflowDecision.APPROUVED, tiersInconnu))
                .hasFieldOrPropertyWithValue("code", "REFERENCE_INTROUVABLE");

        assertThatThrownBy(() -> decider(tache, WorkflowDecision.APPROUVED, journal(CodeJournal.VT, "Interdit", "VENTE", null)))
                .hasFieldOrPropertyWithValue("code", "JOURNAL_INTERDIT");
    }

    @Test
    @DisplayName("Si la création échoue à la fin, l'approbation finale est refusée avec un message clair")
    void echecALaFin() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Journal impossible"));
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "44");
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(tacheEnAttente(instanceId).getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.BQ, "Banque", "IMPOSSIBLE", null));
        em.flush();

        UUID finale = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThatThrownBy(() -> decider(finale, WorkflowDecision.APPROUVED, null))
                .isInstanceOf(ConflitMetierException.class)
                .hasFieldOrPropertyWithValue("code", "JOURNAL_IMPOSSIBLE")
                .hasMessageContaining("Journal comptable")
                .hasMessageContaining("rien n'a été écrit")
                .hasMessageContaining("le module refuse ce journal");
    }

    @Test
    @DisplayName("Un essai vérifie la saisie jusqu'au bout sans rien créer")
    void essaiSimule() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Journal d'essai"));
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_TESTER, Permissions.WORKFLOW_DECISION));
        UUID instanceId = workflows.demarrerEssai(circuit.getId()).getId();
        em.flush();

        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(tacheEnAttente(instanceId).getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.CA, "Caisse", "CAISSE", null));
        em.flush();
        UUID finale = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(finale, WorkflowDecision.APPROUVED, null);
        em.flush();

        assertThat(journaux(CodeJournal.CA)).isEmpty();
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        WorkflowInstanceResponse close = workflows.getInstanceById(instanceId);
        assertThat(close.getStatut()).isEqualTo(StatutWorkflowInstance.APPROUVE);
        assertThat(close.getOperationsEnAttente()).extracting(OperationEnAttenteResponse::statut)
                .containsExactly("SIMULEE");
    }

    @Test
    @DisplayName("Un circuit rejeté abandonne ce qui attendait")
    void rejetAbandonne() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Journal rejeté"));
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "45");
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(tacheEnAttente(instanceId).getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.OD, "Opérations diverses", "OD", null));
        em.flush();

        UUID finale = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(finale)
                .decision(WorkflowDecision.REJETE).commentaire("Doublon").build());
        em.flush();

        assertThat(journaux(CodeJournal.OD)).isEmpty();
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        assertThat(workflows.getInstanceById(instanceId).getOperationsEnAttente())
                .extracting(OperationEnAttenteResponse::statut).containsExactly("ABANDONNEE");
    }

    @Test
    @DisplayName("Renvoyé en révision, le dossier garde la saisie ; l'initiateur la corrige")
    void correctionParLInitiateur() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuitAvecCreation("Journal à corriger"));
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "46");
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(tacheEnAttente(instanceId).getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.RAN, "Report à nouvo", "REPORT", null));
        em.flush();

        UUID relecture = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(relecture)
                .decision(WorkflowDecision.ASK_REVISION).commentaire("Intitulé mal orthographié").build());
        em.flush();

        WorkflowTacheResponse revision = tacheEnAttente(instanceId);
        assertThat(revision.getCorrectionEnAttentePossible()).isTrue();
        OperationEnAttenteResponse op = revision.getOperationsEnAttente().get(0);
        assertThat(op.champs()).isNotEmpty();

        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        Map<UUID, Map<String, Object>> corrections = Map.of(op.id(), Map.of("intitule", "Report à nouveau"));
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(revision.getId())
                .decision(WorkflowDecision.APPROUVED).correctionsEnAttente(corrections).build());
        em.flush();

        UUID reprise = tacheEnAttente(instanceId).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(reprise, WorkflowDecision.APPROUVED, null);
        em.flush();
        em.clear();

        assertThat(journaux(CodeJournal.RAN)).singleElement()
                .satisfies(j -> assertThat(j.getIntitule()).isEqualTo("Report à nouveau"));
    }

    @Test
    @DisplayName("Celui qui a saisi l'entité ne peut pas approuver le circuit en dernier")
    void quatreYeux() {
        CreerWorkflowDefinitionRequest demande = circuitAvecCreation("Journal sans relecteur");
        demande.getEtapes().set(1, etape(2, "Accord du chef", chefDeService));
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(demande);
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "47");

        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(tacheEnAttente(instanceId).getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.HA, "Achats", "ACHAT", null));
        em.flush();
        UUID finale = tacheEnAttente(instanceId).getId();
        assertThatThrownBy(() -> decider(finale, WorkflowDecision.APPROUVED, null))
                .isInstanceOf(ConflitMetierException.class)
                .hasFieldOrPropertyWithValue("code", "QUATRE_YEUX");
    }

    @Test
    @DisplayName("Le lien vers l'entité du circuit est imposé ; les champs modifiés s'écrivent sur elle à la fin")
    void entiteDuCircuitLieeEtModifiee() {
        // Circuit sur les tiers : le journal créé se rattache d'office au tiers du dossier.
        CreerWorkflowDefinitionRequest surTiers = circuitAvecCreation("Journal d'un tiers");
        surTiers.setEntite("TIERS");
        surTiers.setDomaine(null);
        WorkflowDefinitionResponse circuitTiers = workflows.creerDefinition(surTiers);
        assertThat(circuitTiers.getDomaine()).isEqualTo(WorkflowDomaine.COMPTABILITE);
        UUID instanceTiers = demarrerSousDemande(circuitTiers, MakerCheckerEntityName.TIERS, TIERS_CONNU);
        WorkflowTacheResponse saisie = tacheEnAttente(instanceTiers);
        assertThat(saisie.getEntiteACreer().champs()).filteredOn(c -> c.cle().equals("tiersId")).singleElement()
                .satisfies(c -> {
                    assertThat(c.verrouille()).isTrue();
                    assertThat(c.valeurActuelle()).isEqualTo(TIERS_CONNU);
                });
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        // Une autre valeur envoyée pour le lien est remplacée par celle du dossier.
        decider(saisie.getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.VT, "Ventes du tiers", "VENTE", UUID.randomUUID().toString()));
        em.flush();
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        assertThat(workflows.getInstanceById(instanceTiers).getOperationsEnAttente()).singleElement()
                .satisfies(op -> assertThat(op.valeurs()).filteredOn(v -> v.cle().equals("tiersId"))
                        .singleElement().satisfies(v -> assertThat(v.valeur()).isEqualTo(TIERS_CONNU)));

        // Circuit sur les journaux : le valideur renseigne un champ, écrit sur le journal à la fin seulement.
        JournalEntity existant = JournalEntity.builder().id(UUID.randomUUID()).code(CodeJournal.BQ)
                .intitule("Banque").typeJournal("BANQUE").actif(true).build();
        em.persist(existant);
        assertThat(workflows.champsEntite("JOURNAL", "MODIFICATION", null)).extracting(ChampModifiableResponse::cle)
                .contains("code", "intitule", "typeJournal").doesNotContain("id", "codePrefix", "actif");

        CreerWorkflowDefinitionRequest surJournal = CreerWorkflowDefinitionRequest.builder()
                .intitule("Renommer un journal").entite("JOURNAL").actif(true)
                .etapes(new ArrayList<>(List.of(etape(1, "Visa du chef de service", chefDeService),
                        etape(2, "Accord du directeur", directeur))))
                .build();
        CreerEtapeDefinitionRequest visa = surJournal.getEtapes().get(0);
        visa.setModeActionValidation(ValidationStepActionMode.SET_ATTRIBUTE);
        visa.getActeurs().get(0).setFields(new LinkedHashMap<>(Map.of(
                "intitule", Map.of("type", "TEXTE", "libelle", "Intitulé"))));
        WorkflowDefinitionResponse circuitJournal = workflows.creerDefinition(surJournal);
        UUID instanceJournal = demarrerSousDemande(circuitJournal, MakerCheckerEntityName.JOURNAL,
                existant.getId().toString());

        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(tacheEnAttente(instanceJournal).getId())
                .decision(WorkflowDecision.APPROUVED).champsModifiesJson(Map.of("intitule", "Banque principale")).build());
        em.flush();
        em.clear();
        assertThat(em.find(JournalEntity.class, existant.getId()).getIntitule()).isEqualTo("Banque");

        UUID finale = tacheEnAttente(instanceJournal).getId();
        connecter(directeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        decider(finale, WorkflowDecision.APPROUVED, null);
        em.flush();
        em.clear();
        assertThat(em.find(JournalEntity.class, existant.getId()).getIntitule()).isEqualTo("Banque principale");
    }

    // ─── Règles de l'éditeur ─────────────────────────────────────────────────

    @Test
    @DisplayName("L'éditeur refuse une étape de création mal placée, mal configurée ou sur un type non créable")
    void reglesDesEtapesDeCreation() {
        CreerWorkflowDefinitionRequest derniere = circuitAvecCreation("Création en dernier");
        derniere.getEtapes().get(1).setEntiteACreer("JOURNAL");
        derniere.getEtapes().get(0).setEntiteACreer(null);
        assertThatThrownBy(() -> workflows.creerDefinition(derniere))
                .hasFieldOrPropertyWithValue("code", "ETAPE_CREATION_DERNIERE");

        CreerWorkflowDefinitionRequest plusieurs = circuitAvecCreation("Création à plusieurs");
        plusieurs.getEtapes().get(0).setPolitiqueValidation(PolitiqueValidation.EVERY_BODY_CAN_VALIDATE);
        assertThatThrownBy(() -> workflows.creerDefinition(plusieurs))
                .hasFieldOrPropertyWithValue("code", "ETAPE_CREATION_POLITIQUE");

        CreerWorkflowDefinitionRequest memeType = circuitAvecCreation("Journal de journal");
        memeType.setEntite("JOURNAL");
        assertThatThrownBy(() -> workflows.creerDefinition(memeType))
                .hasFieldOrPropertyWithValue("code", "ETAPE_MEME_ENTITE");

        CreerWorkflowDefinitionRequest nonCreable = circuitAvecCreation("Écriture créée");
        nonCreable.getEtapes().get(0).setEntiteACreer("ECRITURE");
        assertThatThrownBy(() -> workflows.creerDefinition(nonCreable))
                .hasFieldOrPropertyWithValue("code", "ETAPE_ENTITE_NON_CREABLE");

        CreerWorkflowDefinitionRequest champInconnu = circuitAvecCreation("Champ inconnu");
        champInconnu.getEtapes().get(0).setChampsCreationObligatoires(List.of("couleur"));
        assertThatThrownBy(() -> workflows.creerDefinition(champInconnu))
                .hasFieldOrPropertyWithValue("code", "CHAMP_INCONNU");

        // Un champ facultatif rendu obligatoire par l'administrateur l'est dans le formulaire.
        CreerWorkflowDefinitionRequest exigeant = circuitAvecCreation("Tiers exigé");
        exigeant.getEtapes().get(0).setChampsCreationObligatoires(List.of("tiersId"));
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(exigeant);
        UUID instanceId = demarrer(circuit, "DEMANDE_JOURNAL", "48");
        assertThat(tacheEnAttente(instanceId).getEntiteACreer().champs())
                .filteredOn(c -> c.cle().equals("tiersId")).singleElement()
                .satisfies(c -> assertThat(c.obligatoire()).isTrue());
    }

    @Test
    @DisplayName("Le valideur ne saisit que les champs retenus à l'étape, et toujours ceux qu'impose le formulaire")
    void champsSaisisALEtape() {
        CreerWorkflowDefinitionRequest aucun = circuitAvecCreation("Journal minimal");
        aucun.getEtapes().get(0).setChampsCreationSaisis(List.of());
        WorkflowDefinitionResponse minimal = workflows.creerDefinition(aucun);
        assertThat(minimal.getEtapes().get(0).getChampsCreationSaisis()).isEmpty();
        UUID instanceId = demarrer(minimal, "DEMANDE_JOURNAL", "49");
        WorkflowTacheResponse tache = tacheEnAttente(instanceId);
        assertThat(tache.getEntiteACreer().champs()).extracting(ChampModifiableResponse::cle)
                .containsExactly("code", "intitule", "typeJournal");
        connecter(chefDeService, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThatThrownBy(() -> decider(tache.getId(), WorkflowDecision.APPROUVED,
                journal(CodeJournal.VT, "Ventes", "VENTE", TIERS_CONNU)))
                .hasFieldOrPropertyWithValue("code", "CHAMP_INCONNU");
        decider(tache.getId(), WorkflowDecision.APPROUVED, journal(CodeJournal.VT, "Ventes", "VENTE", null));

        // Un champ rendu obligatoire est forcément saisi ; un champ inconnu est refusé.
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        CreerWorkflowDefinitionRequest exige = circuitAvecCreation("Journal avec tiers");
        exige.getEtapes().get(0).setChampsCreationSaisis(List.of());
        exige.getEtapes().get(0).setChampsCreationObligatoires(List.of("tiersId"));
        assertThat(workflows.creerDefinition(exige).getEtapes().get(0).getChampsCreationSaisis())
                .containsExactly("tiersId");
        CreerWorkflowDefinitionRequest inconnu = circuitAvecCreation("Journal inconnu");
        inconnu.getEtapes().get(0).setChampsCreationSaisis(List.of("couleur"));
        assertThatThrownBy(() -> workflows.creerDefinition(inconnu))
                .hasFieldOrPropertyWithValue("code", "CHAMP_INCONNU");
    }

    @Test
    @DisplayName("Le type d'un circuit : choisi au catalogue, figé à la mise en service, un seul actif par type")
    void entiteDuCircuit() {
        CreerWorkflowDefinitionRequest sansDomaine = circuitSimple("Opération sans domaine", false);
        sansDomaine.setDomaine(null);
        assertThatThrownBy(() -> workflows.creerDefinition(sansDomaine))
                .hasFieldOrPropertyWithValue("code", "DOMAINE_OBLIGATOIRE");

        CreerWorkflowDefinitionRequest reserve = circuitSimple("Faux standard", false);
        reserve.setEntite(CatalogueEntitesCircuit.TOUS_TYPES);
        assertThatThrownBy(() -> workflows.creerDefinition(reserve))
                .hasFieldOrPropertyWithValue("code", "ENTITE_RESERVEE");

        CreerWorkflowDefinitionRequest inconnue = circuitSimple("Type inconnu", false);
        inconnue.setEntite("LICORNE");
        assertThatThrownBy(() -> workflows.creerDefinition(inconnue))
                .hasFieldOrPropertyWithValue("code", "ENTITE_INCONNUE");

        // Brouillon : le type se change ; le domaine suit le module.
        CreerWorkflowDefinitionRequest journal = circuitSimple("Journaux A", false);
        journal.setEntite("JOURNAL");
        WorkflowDefinitionResponse brouillon = workflows.creerDefinition(journal);
        assertThat(brouillon.getDomaine()).isEqualTo(WorkflowDomaine.COMPTABILITE);
        assertThat(brouillon.isEntiteFigee()).isFalse();
        WorkflowDefinitionResponse change = workflows.modifierDefinition(brouillon.getId(), modification("Journaux A", "TIERS"));
        assertThat(change.getEntite()).isEqualTo("TIERS");

        // Mise en service : le type se fige.
        WorkflowDefinitionResponse actif = workflows.changerStatutDefinition(brouillon.getId(), true);
        assertThat(actif.isEntiteFigee()).isTrue();
        assertThatThrownBy(() -> workflows.modifierDefinition(brouillon.getId(), modification("Journaux A", "JOURNAL")))
                .hasFieldOrPropertyWithValue("code", "ENTITE_FIGEE");
        em.flush();

        // Un seul circuit actif par type pour toutes les unités.
        CreerWorkflowDefinitionRequest second = circuitSimple("Tiers B", false);
        second.setEntite("TIERS");
        WorkflowDefinitionResponse circuitB = workflows.creerDefinition(second);
        assertThatThrownBy(() -> workflows.changerStatutDefinition(circuitB.getId(), true))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEJA_ACTIF");

        // La duplication garde le type mais pas le gel.
        WorkflowDefinitionResponse copie = workflows.dupliquerDefinition(brouillon.getId(), null);
        assertThat(copie.getEntite()).isEqualTo("TIERS");
        assertThat(copie.isEntiteFigee()).isFalse();
    }

    // ─── Outils ──────────────────────────────────────────────────────────────

    private UUID demarrer(WorkflowDefinitionResponse circuit, String objet, String id) {
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        UUID instanceId = workflows.demarrerWorkflowPourEntite(objet, id, Map.of(), null, null, circuit.getCode()).getId();
        em.flush();
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        return instanceId;
    }

    /** Démarre un circuit sur un objet sous maker-checker, avec sa demande en attente. */
    private UUID demarrerSousDemande(WorkflowDefinitionResponse circuit, MakerCheckerEntityName type, String id) {
        MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder().id(UUID.randomUUID())
                .entityName(type).entityPk(id).makerId(demandeur.getId().toString())
                .status(MakerCheckerStatus.PENDING).payload(new LinkedHashMap<>())
                .checkerOperationType(MakerCheckerOperationType.UPDATE)
                .createdAt(Instant.now()).expiredAt(Instant.now().plus(1, ChronoUnit.DAYS)).build();
        em.persist(demande);
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        UUID instanceId = workflows.demarrerWorkflowPourEntite(type.name(), id, Map.of(), demande.getId(),
                MakerCheckerOperationType.UPDATE, circuit.getCode()).getId();
        em.flush();
        connecter(administrateur, EnumSet.allOf(Permissions.class));
        return instanceId;
    }

    private List<JournalEntity> journaux(CodeJournal code) {
        return em.createQuery("select j from JournalEntity j where j.code = :code", JournalEntity.class)
                .setParameter("code", code).getResultList();
    }

    private static Map<String, Object> journal(CodeJournal code, String intitule, String type, String tiersId) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", code.name());
        m.put("intitule", intitule);
        m.put("typeJournal", type);
        if (tiersId != null) {
            m.put("tiersId", tiersId);
        }
        return m;
    }

    private void decider(UUID tache, WorkflowDecision decision, Map<String, Object> entite) {
        workflows.traiterTache(TraitTaskWorkflowRequest.builder().workflowTaskId(tache).decision(decision)
                .entiteACreer(entite).build());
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

    private void connecter(UtilisateurEntity compte, Set<Permissions> sesPermissions) {
        connecte = compte;
        permissions = sesPermissions;
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(compte.getUsername(), "n/a", List.of()));
    }

    /** Deux étapes : la première crée un journal, la seconde relit. */
    private CreerWorkflowDefinitionRequest circuitAvecCreation(String intitule) {
        CreerWorkflowDefinitionRequest demande = circuitSimple(intitule, true);
        demande.getEtapes().get(0).setEntiteACreer("JOURNAL");
        return demande;
    }

    private CreerWorkflowDefinitionRequest circuitSimple(String intitule, boolean actif) {
        return CreerWorkflowDefinitionRequest.builder()
                .intitule(intitule)
                .domaine(WorkflowDomaine.FINANCE)
                .actif(actif)
                .etapes(new ArrayList<>(List.of(
                        etape(1, "Saisie du chef de service", chefDeService),
                        etape(2, "Accord du directeur", directeur))))
                .build();
    }

    private ModifierWorkflowDefinitionRequest modification(String intitule, String entite) {
        return ModifierWorkflowDefinitionRequest.builder()
                .intitule(intitule)
                .entite(entite)
                .etapes(List.of(etape(1, "Saisie du chef de service", chefDeService),
                        etape(2, "Accord du directeur", directeur)))
                .build();
    }

    private static CreerEtapeDefinitionRequest etape(int ordre, String intitule, UtilisateurEntity valideur) {
        return CreerEtapeDefinitionRequest.builder()
                .ordre(ordre)
                .intitule(intitule)
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                .actif(true)
                .acteurs(new ArrayList<>(List.of(CreerActeurDefinitionRequest.builder()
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
