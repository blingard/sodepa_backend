package com.sodepa.erp.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.share.MakerCheckerMapper;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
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
import com.sodepa.erp.workflow.application.creation.OperationsEnAttente;
import com.sodepa.erp.workflow.application.creation.ReglesEntiteCircuit;
import com.sodepa.erp.workflow.application.gouvernance.ComparaisonCircuits;
import com.sodepa.erp.workflow.application.gouvernance.GouvernanceCircuits;
import com.sodepa.erp.workflow.application.gouvernance.ModificationCircuit;
import com.sodepa.erp.workflow.application.handler.DefaultWorkflowEntityHandler;
import com.sodepa.erp.workflow.application.handler.WorkflowEntityHandlerRegistry;
import com.sodepa.erp.workflow.application.operations.CatalogueOperations;
import com.sodepa.erp.workflow.infrastructure.entities.PolitiqueValidation;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowDomaine;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeActeurDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.entities.WorkflowEtapeDefinitionEntity;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowDefinitionRepository;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse;
import com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse.Changement;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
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
 * Gouvernance des circuits, sur un vrai PostgreSQL avec le vrai moteur :
 * l'opération que valide un circuit, le verrou d'une demande en attente,
 * les règles vérifiées dès la demande, l'exécution de la demande approuvée
 * sur la version vue à la demande, et la comparaison lue par le valideur.
 *
 * <p>La soumission elle-même (202, transaction séparée) se vérifie contre
 * le serveur démarré : ici, sans requête d'écran, les actions s'appliquent
 * comme le moteur les applique à l'approbation.</p>
 */
@Import({
        GouvernanceCircuitsIntegrationTest.Configuration.class,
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
        CatalogueOperations.class,
        GouvernanceCircuits.class,
        ComparaisonCircuits.class,
        com.sodepa.erp.workflow.application.creation.CreationsSousCircuit.class,
        com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.class,
})
class GouvernanceCircuitsIntegrationTest extends PostgresIntegrationTest {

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
    private GouvernanceCircuits gouvernance;
    @Autowired
    private CatalogueOperations catalogue;
    @Autowired
    private ComparaisonCircuits comparaison;
    @Autowired
    private WorkflowDefinitionRepository definitions;
    @Autowired
    private ObjectMapper objectMapper;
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
        administrateur = compte("gv_admin", "Checker", "Admin");
        demandeur = compte("gv_demandeur", "Wetjeng", "Désiré");
        chefDeService = compte("gv_chef", "Ngono", "Valérie");
        directeur = compte("gv_directeur", "Essomba", "Paul");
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

    @AfterEach
    void nettoyer() {
        RequestContextHolder.resetRequestAttributes();
    }

    // ─── Opération validée par un circuit ────────────────────────────────────

    @Test
    @DisplayName("Un circuit « Opération métier » nomme l'opération qu'il valide, et il est choisi pour elle")
    void operationValideeEtResolution() {
        assertThat(catalogue.toutes()).containsKeys(GouvernanceCircuits.ACTIVER, GouvernanceCircuits.DESACTIVER,
                GouvernanceCircuits.MODIFIER);

        CreerWorkflowDefinitionRequest surTiers = circuit("Tiers", false);
        surTiers.setEntite("TIERS");
        surTiers.setOperation(GouvernanceCircuits.ACTIVER);
        assertThatThrownBy(() -> workflows.creerDefinition(surTiers))
                .hasFieldOrPropertyWithValue("code", "OPERATION_HORS_OPERATION");

        CreerWorkflowDefinitionRequest inconnue = circuit("Inconnue", false);
        inconnue.setOperation("LICORNE");
        assertThatThrownBy(() -> workflows.creerDefinition(inconnue))
                .hasFieldOrPropertyWithValue("code", "OPERATION_INCONNUE");

        CreerWorkflowDefinitionRequest demande = circuit("Mises en service", true);
        demande.setOperation(GouvernanceCircuits.ACTIVER);
        WorkflowDefinitionResponse dedie = workflows.creerDefinition(demande);
        assertThat(dedie.getOperation()).isEqualTo(GouvernanceCircuits.ACTIVER);
        assertThat(dedie.getOperationLibelle()).isEqualTo("Mettre un circuit de validation en service");
        em.flush();

        // Un seul circuit en service par opération, pour toutes les unités.
        CreerWorkflowDefinitionRequest second = circuit("Mises en service bis", false);
        second.setOperation(GouvernanceCircuits.ACTIVER);
        WorkflowDefinitionResponse doublon = workflows.creerDefinition(second);
        assertThatThrownBy(() -> workflows.changerStatutDefinition(doublon.getId(), true))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEJA_ACTIF");

        // Un circuit « Opération métier » quelconque ne capte rien ; celui qui nomme l'opération, si.
        workflows.creerDefinition(circuit("Opération quelconque", true));
        em.flush();
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThat(workflows.demarrerWorkflowPourEntite("OPERATION", GouvernanceCircuits.ACTIVER + ":" + UUID.randomUUID(),
                Map.of(), null, MakerCheckerOperationType.UPDATE, "WF-" + GouvernanceCircuits.ACTIVER)
                .getWorkflowDefinition().getId()).isEqualTo(dedie.getId());

        // Sans circuit pour elle, l'opération va au circuit standard.
        WorkflowDefinitionEntity standard = standardDecidable();
        assertThat(workflows.demarrerWorkflowPourEntite("OPERATION", GouvernanceCircuits.DESACTIVER + ":" + UUID.randomUUID(),
                Map.of(), null, MakerCheckerOperationType.UPDATE, "WF-" + GouvernanceCircuits.DESACTIVER)
                .getWorkflowDefinition().getId()).isEqualTo(standard.getId());
        connecter(administrateur, EnumSet.allOf(Permissions.class));

        // La copie garde l'opération ; la modification peut la retirer.
        assertThat(workflows.dupliquerDefinition(dedie.getId(), null).getOperation()).isEqualTo(GouvernanceCircuits.ACTIVER);
        ModifierWorkflowDefinitionRequest sansOperation = modification("Mises en service bis");
        sansOperation.setOperation("");
        assertThat(workflows.modifierDefinition(doublon.getId(), sansOperation).getOperation()).isNull();
    }

    // ─── Création d'un circuit, elle-même sous circuit ──────────────────────

    @Test
    @DisplayName("Seul l'administrateur système crée un circuit hors validation, tant qu'aucun circuit dédié n'est en service")
    void creationHorsValidation() {
        when(utilsService.detientUnePermission(Permissions.SYSTEM_CONFIG)).thenReturn(false);
        assertThat(workflows.creationHorsValidation()).as("sans SYSTEM_CONFIG").isFalse();

        when(utilsService.detientUnePermission(Permissions.SYSTEM_CONFIG)).thenReturn(true);
        assertThat(workflows.creationHorsValidation()).as("administrateur, aucun circuit dédié").isTrue();

        CreerWorkflowDefinitionRequest dedie = circuit("Création des circuits", true);
        dedie.setOperation(GouvernanceCircuits.CREER);
        workflows.creerDefinition(dedie);
        em.flush();
        assertThat(workflows.creationHorsValidation()).as("circuit dédié en service").isFalse();
        assertThat(catalogue.toutes()).containsKeys(GouvernanceCircuits.CREER, GouvernanceCircuits.DUPLIQUER);
        assertThat(catalogue.operation(GouvernanceCircuits.CREER).orElseThrow().regle().creation())
                .isEqualTo(com.sodepa.erp.workflow.application.gouvernance.ReglesCreationCircuit.TYPE);
    }

    @Test
    @DisplayName("La création d'un circuit se vérifie sans rien écrire : même cible et même intitulé, doublon probable ; refus sur l'ensemble")
    void verificationDeLaCreation() {
        CreerWorkflowDefinitionRequest tiers = circuit("Création d'un tiers", false);
        tiers.setEntite("TIERS");
        workflows.creerDefinition(tiers);
        em.flush();
        long avant = definitions.count();

        CreerWorkflowDefinitionRequest meme = circuit("  CREATION d'un TIERS ", false);
        meme.setEntite("TIERS");
        var verification = workflows.verifierCreationCircuit(meme);
        assertThat(verification.refusee()).isFalse();
        assertThat(verification.doublonProbable()).isTrue();
        assertThat(verification.constats()).extracting(c -> c.champ()).containsExactly("intitule");

        CreerWorkflowDefinitionRequest inconnue = circuit("Licorne", false);
        inconnue.setOperation("LICORNE");
        assertThat(workflows.verifierCreationCircuit(inconnue).constats())
                .extracting(c -> c.code()).containsExactly("OPERATION_INCONNUE");

        var copie = workflows.verifierDuplicationCircuit(definitions.findAll().stream()
                .filter(d -> "Création d'un tiers".equals(d.getIntitule())).findFirst().orElseThrow().getId(), "Création d'un tiers");
        assertThat(copie.doublonProbable()).isTrue();
        em.flush();
        assertThat(definitions.count()).as("rien d'écrit").isEqualTo(avant);
    }

    // ─── Exécution de la demande approuvée ───────────────────────────────────

    @Test
    @DisplayName("Approuvées, la mise en service, la modification et la mise hors service s'appliquent au nom de l'auteur")
    void demandesApprouvees() {
        WorkflowDefinitionResponse brouillon = workflows.creerDefinition(circuit("Achats", false));
        em.flush();
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_ACTIVER, Permissions.WORKFLOW_CIRCUIT_MODIFIER));

        catalogue.executer(demande(GouvernanceCircuits.ACTIVER, brouillon.getId(), brouillon.getVersion()));
        em.flush();
        WorkflowDefinitionEntity enService = definitions.findById(brouillon.getId()).orElseThrow();
        assertThat(enService.isActif()).isTrue();
        assertThat(enService.isEntiteFigee()).isTrue();

        ModifierWorkflowDefinitionRequest revise = modification("Achats révisés");
        catalogue.executer(demande(GouvernanceCircuits.MODIFIER, brouillon.getId(), enService.getVersion(),
                ModificationCircuit.circuit(revise)));
        em.flush();
        em.clear();
        WorkflowDefinitionEntity modifie = definitions.findById(brouillon.getId()).orElseThrow();
        assertThat(modifie.getIntitule()).isEqualTo("Achats révisés");
        assertThat(modifie.getVersion()).isEqualTo(brouillon.getVersion() + 1);

        UUID secondeEtape = modifie.getEtapes().stream().max(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre))
                .orElseThrow().getId();
        UUID premiereEtape = modifie.getEtapes().stream().min(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre))
                .orElseThrow().getId();
        catalogue.executer(demande(GouvernanceCircuits.MODIFIER, brouillon.getId(), modifie.getVersion(),
                ModificationCircuit.etape(premiereEtape, false)));
        em.flush();
        em.clear();
        assertThat(definitions.findById(brouillon.getId()).orElseThrow().getEtapes())
                .filteredOn(e -> e.getId().equals(premiereEtape)).singleElement()
                .satisfies(e -> assertThat(e.isActif()).isFalse());
        assertThat(secondeEtape).isNotEqualTo(premiereEtape);

        catalogue.executer(demande(GouvernanceCircuits.DESACTIVER, brouillon.getId(), modifie.getVersion()));
        em.flush();
        assertThat(definitions.findById(brouillon.getId()).orElseThrow().isActif()).isFalse();
    }

    @Test
    @DisplayName("Une demande faite sur une autre version du circuit, ou par un auteur qui a perdu le droit, ne s'applique pas")
    void versionEtDroitsALApprobation() {
        WorkflowDefinitionResponse brouillon = workflows.creerDefinition(circuit("Ventes", false));
        em.flush();
        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_CIRCUIT_ACTIVER));

        assertThatThrownBy(() -> catalogue.executer(demande(GouvernanceCircuits.ACTIVER, brouillon.getId(),
                brouillon.getVersion() + 1)))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_MODIFIE_DEPUIS_LA_DEMANDE");

        connecter(demandeur, EnumSet.of(Permissions.WORKFLOW_DECISION));
        assertThatThrownBy(() -> catalogue.executer(demande(GouvernanceCircuits.ACTIVER, brouillon.getId(),
                brouillon.getVersion())))
                .isInstanceOf(AccesRefuseException.class);
        assertThat(definitions.findById(brouillon.getId()).orElseThrow().isActif()).isFalse();
    }

    // ─── Depuis un écran : verrou et règles vérifiées dès la demande ─────────

    @Test
    @DisplayName("Tant qu'une demande attend, le circuit ne change pas et le signale")
    void verrouDUneDemandeEnAttente() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuit("Paie", true));
        em.flush();
        MakerCheckerRequestEntity enAttente = demandeEnAttente(GouvernanceCircuits.MODIFIER, circuit.getId());

        WorkflowDefinitionResponse lu = workflows.getDefinition(circuit.getId());
        assertThat(lu.getDemandeEnAttente()).isNotNull();
        assertThat(lu.getDemandeEnAttente().demandeId()).isEqualTo(enAttente.getId());
        assertThat(lu.getDemandeEnAttente().operation()).isEqualTo(GouvernanceCircuits.MODIFIER);
        assertThat(lu.getDemandeEnAttente().libelle()).isEqualTo("Modifier un circuit de validation en service");
        assertThat(workflows.listerPageDefinitions(org.springframework.data.domain.PageRequest.of(0, 50), null, null,
                null, "Paie", false).getContent())
                .filteredOn(d -> d.getId().equals(circuit.getId())).singleElement()
                .satisfies(d -> assertThat(d.getDemandeEnAttente()).isNotNull());

        depuisUnEcran();
        assertThatThrownBy(() -> workflows.modifierDefinition(circuit.getId(), modification("Paie bis")))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEMANDE_EN_ATTENTE");
        assertThatThrownBy(() -> workflows.changerStatutDefinition(circuit.getId(), false))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEMANDE_EN_ATTENTE");
        UUID etape = circuit.getEtapes().get(0).getId();
        assertThatThrownBy(() -> workflows.changerStatutEtape(circuit.getId(), etape, false))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEMANDE_EN_ATTENTE");

        // Expirée, la demande ne verrouille plus.
        enAttente.setExpiredAt(Instant.now().minus(1, ChronoUnit.MINUTES));
        em.flush();
        RequestContextHolder.resetRequestAttributes();
        assertThat(workflows.getDefinition(circuit.getId()).getDemandeEnAttente()).isNull();
    }

    @Test
    @DisplayName("Depuis un écran, une demande vouée au refus est refusée dès la demande")
    void reglesVerifieesDesLaDemande() {
        CreerWorkflowDefinitionRequest premier = circuit("Tiers A", true);
        premier.setEntite("TIERS");
        workflows.creerDefinition(premier);
        CreerWorkflowDefinitionRequest second = circuit("Tiers B", false);
        second.setEntite("TIERS");
        WorkflowDefinitionResponse brouillon = workflows.creerDefinition(second);
        WorkflowDefinitionResponse enService = workflows.creerDefinition(circuit("Immobilisations", true));
        em.flush();

        depuisUnEcran();
        // Mise en service : un autre circuit tient déjà les tiers.
        assertThatThrownBy(() -> workflows.changerStatutDefinition(brouillon.getId(), true))
                .hasFieldOrPropertyWithValue("code", "CIRCUIT_DEJA_ACTIF");

        // Modification qui laisserait une étape sans valideur.
        ModifierWorkflowDefinitionRequest sansValideur = modification("Immobilisations");
        sansValideur.getEtapes().get(0).setActeurs(new ArrayList<>());
        assertThatThrownBy(() -> workflows.modifierDefinition(enService.getId(), sansValideur))
                .hasFieldOrPropertyWithValue("code", "ETAPE_SANS_VALIDEUR");

        // Une modification ne met pas hors service.
        ModifierWorkflowDefinitionRequest horsService = modification("Immobilisations");
        horsService.setActif(false);
        assertThatThrownBy(() -> workflows.modifierDefinition(enService.getId(), horsService))
                .hasFieldOrPropertyWithValue("code", "HORS_SERVICE_A_PART");

        // Rien n'a changé : l'essai s'est fait sur une copie.
        em.flush();
        em.clear();
        WorkflowDefinitionEntity intact = definitions.findById(enService.getId()).orElseThrow();
        assertThat(intact.getVersion()).isEqualTo(enService.getVersion());
        assertThat(intact.getEtapes()).allSatisfy(e -> assertThat(e.getActeurs()).isNotEmpty());

        // Un brouillon se modifie toujours directement.
        RequestContextHolder.resetRequestAttributes();
        depuisUnEcran();
        assertThat(workflows.modifierDefinition(brouillon.getId(), modification("Tiers B révisé")).getIntitule())
                .isEqualTo("Tiers B révisé");
    }

    // ─── Ce que lit le valideur ──────────────────────────────────────────────

    @Test
    @DisplayName("Le valideur lit, côte à côte, le circuit en service et ce qui est proposé")
    void comparaisonLisible() {
        WorkflowDefinitionResponse circuit = workflows.creerDefinition(circuit("Trésorerie", true));
        em.flush();

        ModifierWorkflowDefinitionRequest revise = modification("Trésorerie révisée");
        revise.setEtapes(new ArrayList<>(List.of(etape(1, "Saisie du chef de service", directeur))));
        ComparaisonCircuitResponse vue = comparaison.comparer(demande(GouvernanceCircuits.MODIFIER, circuit.getId(),
                circuit.getVersion(), ModificationCircuit.circuit(revise)).getPayload()).orElseThrow();
        assertThat(vue.circuitId()).isEqualTo(circuit.getId());
        assertThat(vue.versionChangee()).isFalse();
        assertThat(vue.changements()).extracting(Changement::element)
                .containsExactly("Intitulé", "Étape 1", "Étape 2");
        assertThat(vue.changements().get(0)).isEqualTo(new Changement("Intitulé", "Trésorerie", "Trésorerie révisée"));
        assertThat(vue.changements().get(1).enService()).contains("Ngono");
        assertThat(vue.changements().get(1).propose()).contains("Essomba");
        assertThat(vue.changements().get(2).propose()).isEqualTo("—");

        UUID etape = circuit.getEtapes().get(0).getId();
        assertThat(comparaison.comparer(demande(GouvernanceCircuits.MODIFIER, circuit.getId(), circuit.getVersion() - 1,
                ModificationCircuit.etape(etape, false)).getPayload()).orElseThrow())
                .satisfies(c -> {
                    assertThat(c.versionChangee()).isTrue();
                    assertThat(c.changements()).singleElement().satisfies(l -> {
                        assertThat(l.enService()).isEqualTo("Active");
                        assertThat(l.propose()).isEqualTo("Inactive");
                    });
                });

        assertThat(comparaison.comparer(demande(GouvernanceCircuits.DESACTIVER, circuit.getId(), circuit.getVersion())
                .getPayload()).orElseThrow().changements())
                .containsExactly(new Changement("État", "En service", "Hors service"));
        assertThat(comparaison.comparer(Map.of("operation", "AUTRE", "arguments", List.of()))).isEmpty();
    }

    // ─── Outils ──────────────────────────────────────────────────────────────

    /** La demande telle que l'opération sous circuit l'enregistre : code, libellé, arguments en JSON. */
    private MakerCheckerRequestEntity demande(String operation, UUID circuit, Object... suite) {
        List<Object> arguments = new ArrayList<>();
        arguments.add(objectMapper.convertValue(circuit, Object.class));
        for (Object a : suite) {
            arguments.add(objectMapper.convertValue(a, Object.class));
        }
        Map<String, Object> charge = new LinkedHashMap<>();
        charge.put("operation", operation);
        charge.put("libelle", catalogue.operation(operation).orElseThrow().regle().libelle());
        charge.put("arguments", arguments);
        return MakerCheckerRequestEntity.builder().id(UUID.randomUUID()).entityName(MakerCheckerEntityName.OPERATION)
                .entityPk(GouvernanceCircuits.cle(operation, circuit)).makerId(demandeur.getId().toString())
                .status(MakerCheckerStatus.PENDING).payload(charge)
                .checkerOperationType(MakerCheckerOperationType.UPDATE)
                .createdAt(Instant.now()).expiredAt(Instant.now().plus(30, ChronoUnit.DAYS)).build();
    }

    private MakerCheckerRequestEntity demandeEnAttente(String operation, UUID circuit) {
        MakerCheckerRequestEntity demande = demande(operation, circuit, 1);
        em.persist(demande);
        em.flush();
        return demande;
    }

    /** Le circuit standard, avec un valideur qui peut décider. */
    private WorkflowDefinitionEntity standardDecidable() {
        WorkflowDefinitionEntity standard = definitions.findByCode("CIRCUIT_VALIDATION_STANDARD").orElseGet(() -> {
            WorkflowDefinitionEntity d = WorkflowDefinitionEntity.builder().id(UUID.randomUUID())
                    .code("CIRCUIT_VALIDATION_STANDARD").intitule("Circuit standard").domaine(WorkflowDomaine.GOUVERNANCE)
                    .entite(CatalogueEntitesCircuit.TOUS_TYPES).version(1).actif(true).dateCreation(Instant.now())
                    .etapes(new ArrayList<>()).build();
            d.addEtape(WorkflowEtapeDefinitionEntity.builder().id(UUID.randomUUID()).workflowDefinition(d).ordre(1)
                    .codeEtape("STD-E1").intitule("Visa standard").typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE)
                    .politiqueValidation(PolitiqueValidation.ONLY_ONE_CAN_VALIDATE)
                    .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE).actif(true)
                    .acteurs(new ArrayList<>()).build());
            em.persist(d);
            return d;
        });
        standard.setActif(true);
        WorkflowEtapeDefinitionEntity premiere = standard.getEtapes().stream()
                .min(Comparator.comparing(WorkflowEtapeDefinitionEntity::getOrdre)).orElseThrow();
        premiere.getActeurs().forEach(a -> a.setActif(false));
        premiere.addActeur(WorkflowEtapeActeurDefinitionEntity.builder().id(UUID.randomUUID()).etapeDefinition(premiere)
                .intituleAction("Visa standard").utilisateur(directeur)
                .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE).obligatoire(true).actif(true).build());
        em.flush();
        return standard;
    }

    private static void depuisUnEcran() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    private void connecter(UtilisateurEntity compte, Set<Permissions> sesPermissions) {
        connecte = compte;
        permissions = sesPermissions;
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(compte.getUsername(), "n/a", List.of()));
    }

    private CreerWorkflowDefinitionRequest circuit(String intitule, boolean actif) {
        return CreerWorkflowDefinitionRequest.builder()
                .intitule(intitule)
                .domaine(WorkflowDomaine.FINANCE)
                .actif(actif)
                .etapes(new ArrayList<>(List.of(
                        etape(1, "Saisie du chef de service", chefDeService),
                        etape(2, "Accord du directeur", directeur))))
                .build();
    }

    private ModifierWorkflowDefinitionRequest modification(String intitule) {
        return ModifierWorkflowDefinitionRequest.builder()
                .intitule(intitule)
                .domaine(WorkflowDomaine.FINANCE)
                .etapes(new ArrayList<>(List.of(etape(1, "Saisie du chef de service", chefDeService),
                        etape(2, "Accord du directeur", directeur))))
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
