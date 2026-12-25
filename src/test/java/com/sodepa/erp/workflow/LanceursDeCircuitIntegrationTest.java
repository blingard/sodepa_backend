package com.sodepa.erp.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.application.usecase.AuditEventPublisher;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.authorisation.infrastructure.entities.RegleSodEntity;
import com.sodepa.erp.notification.application.NotificationService;
import com.sodepa.erp.organigramme.infrastructure.adapter.PostesOccupes;
import com.sodepa.erp.organigramme.infrastructure.entities.AffectationPosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.CategorieConvention;
import com.sodepa.erp.organigramme.infrastructure.entities.DelegationPouvoirEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.DerogationPermissionEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.PosteEntity;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.StatutDerogation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeAffectation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeDelegation;
import com.sodepa.erp.organigramme.infrastructure.entities.TypeUniteOrganisationnelle;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.rh.infrastructure.entities.EmployeEntity;
import com.sodepa.erp.rh.infrastructure.entities.Sexe;
import com.sodepa.erp.rh.infrastructure.entities.SituationMatrimoniale;
import com.sodepa.erp.rh.infrastructure.entities.StatutActivite;
import com.sodepa.erp.rh.infrastructure.entities.TypeContrat;
import com.sodepa.erp.share.FileStorageService;
import com.sodepa.erp.share.MakerCheckerMapper;
import com.sodepa.erp.share.MinioService;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.support.PostgresIntegrationTest;
import com.sodepa.erp.user.application.outputs.HabilitationOutput;
import com.sodepa.erp.user.application.outputs.HabilitationOutput.TypeProvenance;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEngine;
import com.sodepa.erp.workflow.application.ControleDerniereEtapeCircuit;
import com.sodepa.erp.workflow.application.DesignationValideur;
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
import com.sodepa.erp.workflow.application.lanceurs.DroitsDeCreation;
import com.sodepa.erp.workflow.application.lanceurs.DroitsDesLanceurs;
import com.sodepa.erp.workflow.application.lanceurs.ReglesLanceurs;
import com.sodepa.erp.workflow.application.operations.CatalogueOperations;
import com.sodepa.erp.workflow.infrastructure.entities.StrategieAssignation;
import com.sodepa.erp.workflow.infrastructure.entities.TypeEtapeWorkflow;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerActeurDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.CreerWorkflowDefinitionRequest.CreerEtapeDefinitionRequest;
import com.sodepa.erp.workflow.presentation.requests.LanceurRequest;
import com.sodepa.erp.workflow.presentation.requests.ModifierWorkflowDefinitionRequest;
import com.sodepa.erp.workflow.presentation.responses.ComparaisonCircuitResponse.Changement;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse;
import com.sodepa.erp.workflow.presentation.responses.WorkflowDefinitionResponse.LanceurResponse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Qui peut lancer un circuit, sur un vrai PostgreSQL avec le vrai moteur de
 * droits : les personnes désignées reçoivent le droit de créer, les autres le
 * perdent, et rien ne bouge pour un circuit qui ne désigne personne.
 */
@Import({
        LanceursDeCircuitIntegrationTest.Configuration.class,
        WorkflowService.class,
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
        UserManagementEngine.class,
        DroitsDesLanceurs.class,
        ReglesLanceurs.class,
})
class LanceursDeCircuitIntegrationTest extends PostgresIntegrationTest {

    private static final Permissions CREER = Permissions.CREATE_EXPRESSION;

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
    private FileStorageService fichiers;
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
    private UserManagementEngine droits;
    @Autowired
    private ComparaisonCircuits comparaison;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private EntityManager em;

    private UniteOrganisationnelleEntity achats;
    private UniteOrganisationnelleEntity ranch;
    private PosteEntity posteAcheteur;
    private PosteEntity posteMagasinier;
    /** Occupe le poste d'acheteur, sans aucun droit de créer. */
    private UtilisateurEntity acheteur;
    /** Occupe le poste de magasinier, qui porte le droit de créer. */
    private UtilisateurEntity magasinier;
    /** Travaille au ranch, sans poste. */
    private UtilisateurEntity bouvier;

    @BeforeEach
    void preparer() {
        achats = unite("LC_ACH", "Service des achats");
        ranch = unite("LC_RAN", "Ranch de Faro");
        posteAcheteur = poste("LC_P1", "Acheteur", achats);
        posteMagasinier = poste("LC_P2", "Magasinier", ranch);
        posteMagasinier.getPermissions().add(CREER);
        acheteur = employe("lc_acheteur", "Ngono", "Valérie", achats, posteAcheteur);
        magasinier = employe("lc_magasinier", "Essomba", "Paul", ranch, posteMagasinier);
        bouvier = employe("lc_bouvier", "Hamadou", "Aïcha", ranch, null);
        em.flush();

        when(utilsService.getCurrentUserData()).thenReturn(new UserData("admin", "Admin", magasinier.getId().toString(),
                Set.of(), "a@sodepa.cm", EnumSet.allOf(Permissions.class), "session", "jwt", "iam", Set.of()));
    }

    @Test
    @DisplayName("Chaque type d'entité connu donne un droit distinct : en désigner un n'en ouvre pas un autre")
    void droitsDistincts() {
        assertThat(DroitsDeCreation.entites().stream().map(e -> DroitsDeCreation.pour(e).orElseThrow()))
                .doesNotHaveDuplicates();
        Set<String> connus = new java.util.HashSet<>();
        Arrays.stream(MakerCheckerEntityName.values()).forEach(e -> connus.add(e.name()));
        assertThat(connus).containsAll(DroitsDeCreation.entites());
        assertThat(DroitsDeCreation.pour("PROFIL_FONCTIONNEL")).isEmpty();
        assertThat(DroitsDeCreation.pour("OPERATION")).isEmpty();
    }

    @Test
    @DisplayName("Le poste désigné reçoit le droit de créer, les autres le perdent, dérogation comprise")
    void leCircuitFaitFoi() {
        deroger(bouvier);
        assertThat(peutCreer(magasinier)).isTrue();
        assertThat(peutCreer(bouvier)).isTrue();
        assertThat(peutCreer(acheteur)).isFalse();

        WorkflowDefinitionResponse brouillon = creer(circuit(false, null, lanceur(posteAcheteur)));
        assertThat(brouillon.getLanceurs()).extracting(LanceurResponse::libelle).containsExactly("Acheteur");
        assertThat(peutCreer(magasinier)).as("un brouillon ne change aucun droit").isTrue();

        workflows.changerStatutDefinition(brouillon.getId(), true);
        vider();
        assertThat(peutCreer(acheteur)).isTrue();
        assertThat(peutCreer(magasinier)).isFalse();
        assertThat(peutCreer(bouvier)).isFalse();
        // Les boutons des écrans et les routes lisent la même chose.
        assertThat(droits.resolveHabilitations(acheteur.getId()))
                .filteredOn(h -> h.permission() == CREER).singleElement()
                .extracting(HabilitationOutput::provenances).asInstanceOf(
                        org.assertj.core.api.InstanceOfAssertFactories.list(HabilitationOutput.Provenance.class))
                .containsExactly(new HabilitationOutput.Provenance(TypeProvenance.CIRCUIT, "Expressions de besoin", null));

        workflows.changerStatutDefinition(brouillon.getId(), false);
        vider();
        assertThat(peutCreer(acheteur)).isFalse();
        assertThat(peutCreer(magasinier)).isTrue();
        assertThat(peutCreer(bouvier)).isTrue();
    }

    @Test
    @DisplayName("Chaque type ouvre à ses lanceurs de quoi consulter, et jamais de quoi agir")
    void consultationPourChaqueType() {
        // Le droit de créer ouvre déjà la liste des périodes ; VIEW_PAIE montrerait aussi les bulletins.
        Set<String> sansAutreDroit = Set.of("PAIE_PERIODE", "PAIE_VARIABLE");
        for (String entite : DroitsDeCreation.entites()) {
            assertThat(DroitsDeCreation.consultation(entite).isEmpty()).as(entite)
                    .isEqualTo(sansAutreDroit.contains(entite));
            assertThat(DroitsDeCreation.consultation(entite)).as(entite)
                    .allMatch(p -> p.name().matches("(GET|LIST|VIEW)_.*"));
        }
        // Choisir un employé ou un fournisseur passe par une liste réduite, sans salaire ni RIB.
        assertThat(DroitsDeCreation.consultation("AFFECTATION_POSTE")).doesNotContain(Permissions.LIST_EMPLOYE);
        assertThat(DroitsDeCreation.consultation("MARCHE_DOSSIER")).doesNotContain(Permissions.LIST_PROVIDERS);
        assertThat(DroitsDeCreation.consultation("OPERATION")).isEmpty();
    }

    @Test
    @DisplayName("Le désigné peut aussi consulter ; les autres gardent leur droit de consulter")
    void consulterCeQuOnCree() {
        posteMagasinier.getPermissions().add(Permissions.LIST_EXPRESSIONS);
        vider();
        assertThat(droitsDe(acheteur)).isEmpty();

        WorkflowDefinitionResponse circuit = creer(circuit(true, null, lanceur(posteAcheteur)));
        assertThat(droitsDe(acheteur)).containsExactlyInAnyOrder(CREER, Permissions.LIST_EXPRESSIONS,
                Permissions.VIEW_EXPRESSION);
        assertThat(droitsDe(magasinier)).containsExactly(Permissions.LIST_EXPRESSIONS);
        assertThat(droitsDe(bouvier)).isEmpty();

        workflows.changerStatutDefinition(circuit.getId(), false);
        vider();
        assertThat(droitsDe(acheteur)).isEmpty();
        assertThat(droitsDe(magasinier)).containsExactlyInAnyOrder(CREER, Permissions.LIST_EXPRESSIONS);
    }

    @Test
    @DisplayName("Une personne, une unité, ou le délégataire d'un poste désigné peuvent lancer")
    void personneUniteEtDelegation() {
        WorkflowDefinitionResponse circuit = creer(circuit(true, null,
                new LanceurRequest(null, bouvier.getId(), null), new LanceurRequest(null, null, achats.getId())));
        assertThat(peutCreer(bouvier)).isTrue();
        assertThat(peutCreer(acheteur)).isTrue();
        assertThat(peutCreer(magasinier)).isFalse();

        em.persist(DelegationPouvoirEntity.builder().id(UUID.randomUUID()).delegant(acheteur).delegataire(magasinier)
                .typeDelegation(TypeDelegation.values()[0]).dateDebut(Instant.now().minus(1, ChronoUnit.DAYS))
                .dateFin(Instant.now().plus(1, ChronoUnit.DAYS)).statut(StatutDelegation.ACTIVE).build());
        vider();
        assertThat(peutCreer(magasinier)).isTrue();

        // Vider la liste rend le droit à qui l'avait.
        ModifierWorkflowDefinitionRequest ouvert = modification();
        ouvert.setLanceurs(List.of());
        assertThat(workflows.modifierDefinition(circuit.getId(), ouvert).getLanceurs()).isEmpty();
        vider();
        assertThat(peutCreer(bouvier)).isFalse();
        assertThat(peutCreer(magasinier)).isTrue();
    }

    @Test
    @DisplayName("Le circuit d'une unité passe avant le circuit commun, pour les gens de cette unité seulement")
    void circuitDeLUnite() {
        creer(circuit(true, null, lanceur(posteAcheteur)));
        assertThat(peutCreer(magasinier)).isFalse();
        creer(circuit(true, ranch.getId()));
        vider();
        assertThat(peutCreer(magasinier)).as("le circuit du ranch ne désigne personne").isTrue();
        assertThat(peutCreer(bouvier)).isFalse();
        assertThat(peutCreer(acheteur)).isTrue();

        assertThatThrownBy(() -> workflows.creerDefinition(circuit(false, ranch.getId(), lanceur(posteAcheteur))))
                .hasFieldOrPropertyWithValue("code", "LANCEUR_HORS_UNITE");
    }

    @Test
    @DisplayName("Les lanceurs suivent la copie et la modification ; une désignation impossible est refusée")
    void copieModificationEtRefus() {
        WorkflowDefinitionResponse circuit = creer(circuit(true, null, lanceur(posteAcheteur), lanceur(posteAcheteur)));
        assertThat(circuit.getLanceurs()).hasSize(1);
        assertThat(workflows.dupliquerDefinition(circuit.getId(), null).getLanceurs())
                .extracting(LanceurResponse::posteId).containsExactly(posteAcheteur.getId());
        assertThat(workflows.modifierDefinition(circuit.getId(), modification()).getLanceurs())
                .as("absents de la demande, ils ne changent pas").hasSize(1);

        assertThatThrownBy(() -> workflows.creerDefinition(circuit(false, null,
                new LanceurRequest(posteAcheteur.getId(), acheteur.getId(), null))))
                .hasFieldOrPropertyWithValue("code", "LANCEUR_INVALIDE");
        assertThatThrownBy(() -> workflows.creerDefinition(circuit(false, null,
                new LanceurRequest(UUID.randomUUID(), null, null))))
                .hasFieldOrPropertyWithValue("code", "LANCEUR_INCONNU");
        CreerWorkflowDefinitionRequest surProfil = circuit(false, null, lanceur(posteAcheteur));
        surProfil.setEntite("PROFIL_FONCTIONNEL");
        assertThatThrownBy(() -> workflows.creerDefinition(surProfil))
                .hasFieldOrPropertyWithValue("code", "LANCEURS_IMPOSSIBLES");
    }

    @Test
    @DisplayName("Désigner quelqu'un qui cumulerait deux droits interdits est refusé à la mise en service")
    void cumulInterdit() {
        em.persist(RegleSodEntity.builder().codeRegle("LC_SOD").libelle("Demander et valider")
                .typeIncompatibilite("PERMISSION_VS_PERMISSION").elementA(CREER.name())
                .elementB(Permissions.VALIDATE_PROVIDER.name()).regleGestionRef("RG-ESSAI").bloquant(true).actif(true).build());
        posteAcheteur.getPermissions().add(Permissions.VALIDATE_PROVIDER);
        vider();

        WorkflowDefinitionResponse brouillon = creer(circuit(false, null, lanceur(posteAcheteur)));
        assertThatThrownBy(() -> workflows.changerStatutDefinition(brouillon.getId(), true))
                .hasFieldOrPropertyWithValue("code", "CONFLIT_SOD");
    }

    @Test
    @DisplayName("Le valideur d'une demande de gouvernance voit qui pourra lancer")
    void comparaisonLueParLeValideur() {
        WorkflowDefinitionResponse circuit = creer(circuit(false, null, lanceur(posteAcheteur)));
        assertThat(comparer(GouvernanceCircuits.ACTIVER, circuit))
                .contains(new Changement("Peuvent lancer", "Quiconque a le droit de créer", "poste Acheteur"));

        ModifierWorkflowDefinitionRequest autre = modification();
        autre.setLanceurs(List.of(new LanceurRequest(null, bouvier.getId(), null), new LanceurRequest(null, null, ranch.getId())));
        assertThat(comparer(GouvernanceCircuits.MODIFIER, circuit, ModificationCircuit.circuit(autre)))
                .contains(new Changement("Peuvent lancer", "poste Acheteur", "Aïcha Hamadou, unité Ranch de Faro"));
        assertThat(comparer(GouvernanceCircuits.MODIFIER, circuit, ModificationCircuit.circuit(modification())))
                .extracting(Changement::element).doesNotContain("Peuvent lancer");
    }

    // ─── Outils ──────────────────────────────────────────────────────────────

    private List<Changement> comparer(String operation, WorkflowDefinitionResponse circuit, Object... suite) {
        List<Object> arguments = new ArrayList<>(List.of(circuit.getId().toString(), circuit.getVersion()));
        for (Object a : suite) {
            arguments.add(objectMapper.convertValue(a, Object.class));
        }
        Map<String, Object> donnees = new LinkedHashMap<>();
        donnees.put("operation", operation);
        donnees.put("arguments", arguments);
        return comparaison.comparer(donnees).orElseThrow().changements();
    }

    private boolean peutCreer(UtilisateurEntity compte) {
        return droitsDe(compte).contains(CREER);
    }

    private Set<Permissions> droitsDe(UtilisateurEntity compte) {
        return droits.resolveEffectivePermissions(compte.getId());
    }

    private void vider() {
        em.flush();
        em.clear();
    }

    private WorkflowDefinitionResponse creer(CreerWorkflowDefinitionRequest demande) {
        WorkflowDefinitionResponse cree = workflows.creerDefinition(demande);
        vider();
        return cree;
    }

    private static LanceurRequest lanceur(PosteEntity poste) {
        return new LanceurRequest(poste.getId(), null, null);
    }

    private CreerWorkflowDefinitionRequest circuit(boolean actif, UUID uniteId, LanceurRequest... lanceurs) {
        return CreerWorkflowDefinitionRequest.builder().intitule("Expressions de besoin").entite("EXPRESSION_BESOIN")
                .uniteOrganisationnelleId(uniteId).actif(actif).lanceurs(new ArrayList<>(List.of(lanceurs)))
                .etapes(new ArrayList<>(List.of(visa()))).build();
    }

    private ModifierWorkflowDefinitionRequest modification() {
        return ModifierWorkflowDefinitionRequest.builder().intitule("Expressions de besoin")
                .etapes(new ArrayList<>(List.of(visa()))).build();
    }

    /** Le valideur détient le droit que la dernière étape exige. */
    private CreerEtapeDefinitionRequest visa() {
        return CreerEtapeDefinitionRequest.builder().ordre(1).intitule("Visa")
                .typeEtape(TypeEtapeWorkflow.VALIDATION_HUMAINE).actif(true)
                .acteurs(new ArrayList<>(List.of(CreerActeurDefinitionRequest.builder().intituleAction("Viser")
                        .utilisateurId(valideur().getId())
                        .strategieAssignation(StrategieAssignation.POSTE_SPECIFIQUE).build())))
                .build();
    }

    private UtilisateurEntity valideur;

    private UtilisateurEntity valideur() {
        if (valideur == null) {
            PosteEntity directeur = poste("LC_P3", "Directeur", achats);
            Arrays.stream(Permissions.values())
                    .filter(p -> p != CREER)
                    .forEach(directeur.getPermissions()::add);
            valideur = employe("lc_directeur", "Mbarga", "Claude", achats, null);
            em.persist(AffectationPosteEntity.builder().id(UUID.randomUUID()).poste(directeur)
                    .employe(em.createQuery("SELECT e FROM EmployeEntity e WHERE e.utilisateur.id = :id", EmployeEntity.class)
                            .setParameter("id", valideur.getId()).getSingleResult())
                    .typeAffectation(TypeAffectation.TITULAIRE).dateDebut(LocalDate.of(2026, 1, 1))
                    .statut(StatutAffectation.ACTIF).build());
            em.flush();
        }
        return valideur;
    }

    private void deroger(UtilisateurEntity compte) {
        em.persist(DerogationPermissionEntity.builder().id(UUID.randomUUID()).utilisateur(compte).permission(CREER)
                .motif("Essai").dateDebut(Instant.now().minus(1, ChronoUnit.DAYS))
                .dateFin(Instant.now().plus(1, ChronoUnit.DAYS)).statut(StatutDerogation.ACTIVE)
                .dateCreation(Instant.now()).build());
        em.flush();
    }

    private UniteOrganisationnelleEntity unite(String code, String intitule) {
        UniteOrganisationnelleEntity u = UniteOrganisationnelleEntity.builder().id(UUID.randomUUID()).code(code)
                .intitule(intitule).typeUnite(TypeUniteOrganisationnelle.DIRECTION).materializedPath("/" + code)
                .dateCreation(LocalDate.of(2000, 1, 1)).build();
        em.persist(u);
        return u;
    }

    private PosteEntity poste(String code, String intitule, UniteOrganisationnelleEntity unite) {
        PosteEntity p = PosteEntity.builder().id(UUID.randomUUID()).codePoste(code).intitule(intitule)
                .uniteOrganisationnelle(unite).categorieConvention(CategorieConvention.CADRE_DIRIGEANT)
                .permissions(new java.util.HashSet<>()).build();
        em.persist(p);
        return p;
    }

    private UtilisateurEntity employe(String username, String nom, String prenom, UniteOrganisationnelleEntity unite,
                                      PosteEntity poste) {
        UtilisateurEntity compte = UtilisateurEntity.builder().id(UUID.randomUUID()).username(username).nom(nom)
                .prenom(prenom).email(username + "@sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(compte);
        EmployeEntity employe = EmployeEntity.builder().id(UUID.randomUUID()).matricule(username.toUpperCase()).nom(nom)
                .prenom(prenom).sexe(Sexe.F).dateNaissance(LocalDate.of(1990, 1, 1))
                .situationMatrimoniale(SituationMatrimoniale.CELIBATAIRE).nombreEnfantsACharge(0)
                .typeContrat(TypeContrat.CDI).dateEmbauche(LocalDate.of(2026, 1, 1))
                .statutActivite(StatutActivite.EN_FONCTION).uniteOrganisationnelle(unite).utilisateur(compte).build();
        em.persist(employe);
        if (poste != null) {
            em.persist(AffectationPosteEntity.builder().id(UUID.randomUUID()).employe(employe).poste(poste)
                    .typeAffectation(TypeAffectation.TITULAIRE).dateDebut(LocalDate.of(2026, 1, 1))
                    .statut(StatutAffectation.ACTIF).build());
        }
        return compte;
    }
}
