package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.nomenclature.application.inputs.ModifierElementInput;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.adapter.NomenclatureAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.plan.application.controle.ChampModifie;
import com.sodepa.erp.budgetaire.plan.application.controle.EcartPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.inputs.AnalyserPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ComparerPlansInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.EcartsPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ImporterPlanInput;
import com.sodepa.erp.budgetaire.plan.application.outputs.ComparaisonPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.NoeudPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.RapportPlanOutput;
import com.sodepa.erp.budgetaire.plan.application.outputs.StatutPlanVersion;
import com.sodepa.erp.budgetaire.plan.application.outputs.VersionPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.HistoriquePlansAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.ModelePlanExcel;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTION;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTIVITE;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.PROGRAMME;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.TACHE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * US-BUD-106 sur PostgreSQL : un plan de codification importé d'un classeur,
 * soumis avec sa version signée, validé par un second utilisateur.
 *
 * <p>
 * Le classeur est celui que l'ERP fait télécharger ({@link ModelePlanExcel}),
 * relu par le vrai lecteur ; les pièces passent par la vraie GED (MinIO
 * doublé). Le plan du guide (IT-P01) gagne une activité, confie son programme
 * à a.diallo et retire IT-P01-A01-02 au 1er janvier 2027.
 * </p>
 */
@DisplayName("US-BUD-106 — import du plan de codification sur PostgreSQL")
class PlanCodificationIntegrationTest extends BudgetaireIntegrationTest {

    private static final LocalDate PREMIER_JANVIER = LocalDate.of(2027, 1, 1);
    private static final byte[] PDF = "%PDF-1.7\nPlan de codification DG/2026/118 signé".getBytes(StandardCharsets.UTF_8);

    @Autowired private TestEntityManager em;
    @Autowired private PlanCodificationAdapter adapter;
    @Autowired private NomenclatureAdapter nomenclature;
    @Autowired private LigneBudgetaireAdapter lignes;
    @Autowired private ModelePlanExcel modele;
    @Autowired private PlanVersionRepository versions;
    @Autowired private HistoriquePlansAdapter historique;
    @Autowired private ElementProgrammatiqueRepository elements;

    private JeuBudgetaire jeu;
    private UUID diallo;

    @BeforeEach
    void preparer() {
        jeu = JeuBudgetaire.enBase(em);
        UtilisateurEntity utilisateur = UtilisateurEntity.builder().id(UUID.randomUUID()).username("a.diallo")
                .nom("Diallo").prenom("Awa").email("a.diallo@sodepa.cm").iam(UUID.randomUUID()).actif(true)
                .natureCompte(NatureCompte.EMPLOYE).build();
        em.persist(utilisateur);
        em.flush();
        diallo = utilisateur.getId();
    }

    // ─── Classeurs ──────────────────────────────────────────────────────────

    private static ElementPlan ligne(String code, NiveauProgrammatique niveau, String parent, String responsable) {
        return new ElementPlan(code, niveau, parent, "Élément " + code, null, null, responsable, List.of(), true, null);
    }

    /** Le plan du guide, sauf IT-P01-A01-02 ; plus IT-P01-A01-03 ; programme confié à a.diallo. */
    private byte[] nouveauPlan() {
        List<ElementPlan> plan = new ArrayList<>(List.of(
                ligne("IT-P01", PROGRAMME, null, "a.diallo"),
                ligne("IT-P01-A01", ACTION, "IT-P01", null),
                ligne("IT-P01-A01-01", ACTIVITE, "IT-P01-A01", null),
                ligne("IT-P01-A01-01-T01", TACHE, "IT-P01-A01-01", null),
                ligne("IT-P01-A01-03", ACTIVITE, "IT-P01-A01", null)));
        plan.addAll(autresElementsActifs());
        return modele.produire(plan);
    }

    /**
     * Les éléments actifs hors du jeu (si la base en porte), recopiés tels
     * quels : le fichier décrit tout le plan, ils ne doivent pas être retirés.
     */
    private List<ElementPlan> autresElementsActifs() {
        List<ElementProgrammatiqueEntity> tous = elements.findAll();
        return tous.stream()
                .filter(ElementProgrammatiqueEntity::isActif)
                .filter(e -> !e.getCode().startsWith("IT-"))
                .map(e -> new ElementPlan(e.getCode(), e.getNiveau(),
                        tous.stream().filter(p -> p.getId().equals(e.getParentId())).map(ElementProgrammatiqueEntity::getCode)
                                .findFirst().orElse(null),
                        e.getLibelle(), e.getDescription(), null, null, List.of(), true, null))
                .toList();
    }

    private static MockMultipartFile xlsx(byte[] contenu) {
        return new MockMultipartFile("fichier", "plan-codification.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenu);
    }

    private SubmissionOutput soumettre(byte[] classeur) {
        return soumettre(classeur, "DG/2026/118", PREMIER_JANVIER);
    }

    private SubmissionOutput soumettre(byte[] classeur, String reference, LocalDate dateEffet) {
        connecte(CHEF_BUDGET);
        return adapter.initImporter(new ImporterPlanInput(xlsx(classeur),
                new MockMultipartFile("document", "plan-signe.pdf", "application/pdf", PDF),
                reference, LocalDate.of(2026, 11, 27), dateEffet));
    }

    private void valider(SubmissionOutput soumission) {
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    private static EcartPlan ecart(List<EcartPlan> ecarts, String code) {
        return ecarts.stream().filter(e -> code.equals(e.code())).findFirst().orElseThrow();
    }

    // ─── Tests ──────────────────────────────────────────────────────────────

    @Test
    @DisplayName("analyse, soumission et validation : création appliquée, retrait programmé au 1er janvier")
    void importValide() {
        RapportPlanOutput rapport = adapter.analyser(new AnalyserPlanInput(xlsx(nouveauPlan()), PREMIER_JANVIER));
        assertThat(rapport.valide()).as(() -> rapport.erreurs().toString()).isTrue();
        assertThat(ecart(rapport.ecarts(), "IT-P01-A01-03").type()).isEqualTo(TypeEcart.CREATION);
        assertThat(ecart(rapport.ecarts(), "IT-P01").type()).isEqualTo(TypeEcart.MODIFICATION);
        assertThat(ecart(rapport.ecarts(), "IT-P01-A01-02").type()).isEqualTo(TypeEcart.RETRAIT);

        assertThat(ecart(rapport.ecarts(), "IT-P01").champs())
                .as("le rapport nomme le responsable (#290)")
                .contains(new ChampModifie("responsable", null, "Awa Diallo (a.diallo)"));

        SubmissionOutput soumission = soumettre(nouveauPlan());
        em.flush();
        em.clear();

        PlanVersionEntity soumise = versions.findById(soumission.entityId()).orElseThrow();
        assertThat(soumise.getEtat()).isEqualTo(EtatPlanVersion.SOUMISE);
        assertThat(soumise.getNumero()).as("numéro attribué par la base").isNotNull();
        assertThat(soumise.getDocumentSigneId()).isNotNull();
        assertThat(soumise.getFichierImportId()).isNotNull();
        assertThat(adapter.ecarts(new EcartsPlanInput(soumise.getId(), TypeEcart.RETRAIT, PageRequest.of(0, 20)))
                .content()).extracting(EcartPlan::code).contains("IT-P01-A01-02");
        // Conservé par identifiant, lu par nom : la validation, plus bas, compare toujours les identifiants.
        assertThat(ecart(adapter.ecarts(new EcartsPlanInput(soumise.getId(), TypeEcart.MODIFICATION,
                PageRequest.of(0, 20))).content(), "IT-P01").champs())
                .contains(new ChampModifie("responsable", null, "Awa Diallo (a.diallo)"));

        valider(soumission);

        assertThat(versions.findById(soumission.entityId()).orElseThrow().getEtat()).isEqualTo(EtatPlanVersion.VALIDEE);
        ElementProgrammatiqueEntity cree = elements.findByCode("IT-P01-A01-03")
                .orElseThrow();
        assertThat(cree.getParentId()).isEqualTo(jeu.action);
        assertThat(cree.getCreePar()).isEqualTo(CHEF_BUDGET);
        assertThat(cree.getValidePar()).isEqualTo(VALIDATEUR);
        assertThat(elements.findById(jeu.programme).orElseThrow().getResponsableId()).isEqualTo(diallo);
        ElementProgrammatiqueEntity retire = elements.findById(jeu.suiviSanitaire).orElseThrow();
        assertThat(retire.isActif()).as("retiré au 1er janvier, pas avant").isTrue();
        assertThat(retire.getRetraitPrevuLe()).isEqualTo(PREMIER_JANVIER);
        assertThat(retire.getRetraitVersionId()).isEqualTo(soumission.entityId());

        // L'élément retiré au 1er janvier 2027 ne reçoit plus de ligne de l'exercice 2027.
        connecte(CHEF_BUDGET);
        assertThatThrownBy(() -> lignes.initCreer(new CreerLigneInput(jeu.exercice2027, jeu.structureNdokayo,
                jeu.suiviSanitaire, jeu.produitsVeterinaires, jeu.ressourcesPropres, 1_000_000L)))
                .satisfies(e -> assertCode(e, "ELEMENT_RETIRE"));
    }

    @Test
    @DisplayName("historique : chaque version se relit telle que signée, et deux versions se comparent")
    void historiqueDesVersions() {
        valider(soumettre(nouveauPlan()));
        List<ElementPlan> plan2028 = new ArrayList<>(List.of(
                ligne("IT-P01", PROGRAMME, null, "a.diallo"),
                ligne("IT-P01-A01", ACTION, "IT-P01", null),
                ligne("IT-P01-A01-01", ACTIVITE, "IT-P01-A01", null),
                ligne("IT-P01-A01-01-T01", TACHE, "IT-P01-A01-01", null),
                ligne("IT-P01-A01-01-T02", TACHE, "IT-P01-A01-01", null)));
        plan2028.addAll(autresElementsActifs());
        // Encore actif jusqu'au 1er janvier 2027 : le plan 2028 ne le reprend pas non plus.
        SubmissionOutput soumission2028 = soumettre(modele.produire(plan2028), "DG/2027/090", LocalDate.of(2028, 1, 1));
        em.flush();
        em.clear();

        List<VersionPlanOutput> liste = historique.lister(PageRequest.of(0, 2)).content();

        assertThat(liste).extracting(VersionPlanOutput::referenceSignature).containsExactly("DG/2027/090", "DG/2026/118");
        assertThat(liste).extracting(VersionPlanOutput::statut)
                .containsExactly(StatutPlanVersion.SOUMISE, StatutPlanVersion.PROGRAMMEE);

        UUID v2027 = liste.get(1).id();
        List<NoeudPlanOutput> arbre = historique.consulter(v2027).arbre();
        NoeudPlanOutput programme = arbre.stream().filter(n -> n.code().equals("IT-P01")).findFirst().orElseThrow();
        assertThat(programme.responsable()).isEqualTo("a.diallo");
        assertThat(programme.responsableNom()).isEqualTo("Awa Diallo");
        assertThat(programme.enfants()).singleElement()
                .satisfies(a -> assertThat(a.responsableNom()).as("action sans responsable").isNull());
        assertThat(programme.enfants()).singleElement().satisfies(a -> assertThat(a.enfants())
                .extracting(NoeudPlanOutput::code).containsExactly("IT-P01-A01-01", "IT-P01-A01-03"));

        ComparaisonPlanOutput differences = historique.comparer(
                new ComparerPlansInput(v2027, soumission2028.entityId()));
        assertThat(differences.ecarts()).extracting(EcartPlan::type, EcartPlan::code).containsExactly(
                tuple(TypeEcart.CREATION, "IT-P01-A01-01-T02"), tuple(TypeEcart.RETRAIT, "IT-P01-A01-03"));
        assertThat(differences.totaux().crees()).isEqualTo(1);
        assertThat(differences.totaux().retires()).isEqualTo(1);

        // Sans version d'arrivée : la nomenclature du jour, où le retrait de 2027 n'est pas encore appliqué.
        assertThat(historique.comparer(new ComparerPlansInput(v2027, null)).ecarts())
                .extracting(EcartPlan::type, EcartPlan::code)
                .containsExactly(tuple(TypeEcart.CREATION, "IT-P01-A01-02"));
        assertThatThrownBy(() -> historique.comparer(new ComparerPlansInput(v2027, v2027)))
                .satisfies(e -> assertCode(e, "VERSIONS_IDENTIQUES"));
    }

    @Test
    @DisplayName("un parent absent du fichier : rapport en erreur, rien d'écrit à la soumission")
    void parentInconnu() {
        byte[] classeur = modele.produire(List.of(
                ligne("IT-P01", PROGRAMME, null, "a.diallo"),
                ligne("IT-P01-A01", ACTION, "IT-P01", null),
                ligne("IT-P01-A01-01", ACTIVITE, "IT-P01-A09", null)));

        RapportPlanOutput rapport = adapter.analyser(new AnalyserPlanInput(xlsx(classeur), PREMIER_JANVIER));

        assertThat(rapport.valide()).isFalse();
        assertThat(rapport.erreurs()).extracting(ErreurPlan::code).contains("PARENT_INCONNU");
        int soumisesAvant = versions.findByEtat(EtatPlanVersion.SOUMISE).size();
        assertThatThrownBy(() -> soumettre(classeur)).satisfies(e -> assertCode(e, "PLAN_EN_ERREUR"));
        assertThat(versions.findByEtat(EtatPlanVersion.SOUMISE)).hasSize(soumisesAvant);
    }

    @Test
    @DisplayName("tant que l'import attend, la nomenclature ne se modifie pas à l'écran")
    void nomenclatureFigeePendantLAttente() {
        soumettre(nouveauPlan());
        em.flush();

        connecte(CHEF_BUDGET);
        assertThatThrownBy(() -> nomenclature.initModifier(new ModifierElementInput(jeu.action, "Santé du troupeau",
                null, null, List.of()))).satisfies(e -> assertCode(e, "PLAN_EN_ATTENTE"));
    }

    @Test
    @DisplayName("une nomenclature modifiée entre l'import et la validation : validation refusée, version toujours soumise")
    void nomenclatureModifieeEntreTemps() {
        SubmissionOutput soumission = soumettre(nouveauPlan());
        em.flush();
        em.clear();
        // Modification passée par un autre chemin (base, reprise…) pendant l'attente.
        ElementProgrammatiqueEntity action = elements.findById(jeu.action).orElseThrow();
        action.setLibelle("Libellé changé entre-temps");
        elements.saveAndFlush(action);
        em.clear();

        connecte(VALIDATEUR);
        assertThatThrownBy(() -> adapter.decider(new DeciderDemandeInput(soumission.requestId(),
                MakerCheckerStatus.ACCEPTED, null))).satisfies(e -> assertCode(e, "PLAN_MODIFIE_ENTRE_TEMPS"));

        em.clear();
        assertThat(versions.findById(soumission.entityId()).orElseThrow().getEtat()).isEqualTo(EtatPlanVersion.SOUMISE);
        assertThat(elements.findByCode("IT-P01-A01-03")).isEmpty();
    }
}
