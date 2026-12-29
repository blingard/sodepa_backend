package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.plan.application.controle.ChampModifie;
import com.sodepa.erp.budgetaire.plan.application.controle.TypeEcart;
import com.sodepa.erp.budgetaire.plan.application.inputs.EcartsPlanInput;
import com.sodepa.erp.budgetaire.plan.application.inputs.ImporterPlanInput;
import com.sodepa.erp.budgetaire.plan.application.lecture.ContenuPlanBrut;
import com.sodepa.erp.budgetaire.plan.application.lecture.LecteurPlan;
import com.sodepa.erp.budgetaire.plan.application.lecture.LignePlanBrute;
import com.sodepa.erp.budgetaire.plan.application.outputs.RapportPlanOutput;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.PlanCodificationAdapter;
import com.sodepa.erp.budgetaire.plan.infrastructure.adapter.RetraitsPlanCodification;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.ChampEcart;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.EtatPlanVersion;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEcartEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionElementEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.entities.PlanVersionEntity;
import com.sodepa.erp.budgetaire.plan.infrastructure.event.ImportPlanEvent;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.ModelePlanExcel;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionEcartRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionElementRepository;
import com.sodepa.erp.budgetaire.plan.infrastructure.repo.PlanVersionRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Règles de l'import d'un plan de codification (US-BUD-106) : soumission
 * d'une version signée et décision du second utilisateur.
 *
 * <p>
 * Le lecteur de classeur est doublé : son travail est éprouvé par
 * {@link LecteurPlanExcelTest}, les contrôles par {@link ControlesPlanTest}.
 * Ici, ce que l'adaptateur ajoute : pièces de la signature, succession des
 * versions, exclusion des demandes concurrentes, rien d'écrit sur un fichier
 * en erreur, contrôles rejoués à la validation. Le parcours complet, avec la
 * base, est dans {@code PlanCodificationIntegrationTest}.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class PlanCodificationAdapterTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-12-13T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final LocalDate AUJOURDHUI = LocalDate.of(2026, 12, 13);
    private static final LocalDate PREMIER_JANVIER = LocalDate.of(2027, 1, 1);

    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";
    private static final UUID DIALLO = UUID.fromString("d1a11000-0000-4000-8000-000000000001");

    @Mock private UtilsService utilsService;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private LecteurPlan lecteur;
    @Mock private ModelePlanExcel modelePlan;
    @Mock private ElementProgrammatiqueRepository elementRepository;
    @Mock private UserRepository utilisateurRepository;
    @Mock private UsageReferentiels usageReferentiels;
    @Mock private PlanVersionRepository versionRepository;
    @Mock private PlanVersionElementRepository instantaneRepository;
    @Mock private PlanVersionEcartRepository ecartRepository;
    @Mock private GedService ged;
    @Mock private DocumentGedRepository documentRepository;
    @Mock private RetraitsPlanCodification retraits;
    @Mock private ChronogrammeCampagne chronogramme;

    private PlanCodificationAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new PlanCodificationAdapter(utilsService,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE),
                lecteur, modelePlan, elementRepository, utilisateurRepository, usageReferentiels, versionRepository,
                instantaneRepository, ecartRepository, ged, documentRepository, retraits, chronogramme, HORLOGE);
        lenient().when(demandeRepository.findAllByEntityNameAndStatus(any(), eq(MakerCheckerStatus.PENDING), any()))
                .thenReturn(Page.empty());
        lenient().when(utilisateurRepository.findByUsername("a.diallo")).thenReturn(Optional.of(diallo(true)));
    }

    // ─── Outils ─────────────────────────────────────────────────────────────

    private static UtilisateurEntity diallo(boolean actif) {
        return UtilisateurEntity.builder().id(DIALLO).username("a.diallo").nom("Diallo").prenom("Awa").actif(actif)
                .build();
    }

    private void connecte(String userId) {
        lenient().when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static MultipartFile classeur() {
        return new MockMultipartFile("fichier", "plan.xlsx", "application/octet-stream", new byte[]{'P', 'K', 3, 4});
    }

    private static MultipartFile pdf() {
        return new MockMultipartFile("document", "plan-signe.pdf", "application/pdf",
                "%PDF-1.7 plan signé".getBytes(StandardCharsets.US_ASCII));
    }

    private static ImporterPlanInput import_(LocalDate dateEffet) {
        return new ImporterPlanInput(classeur(), pdf(), " DG/2026/118 ", LocalDate.of(2026, 12, 10), dateEffet);
    }

    /** Le lecteur rend un plan d'un seul programme, P01, confié à a.diallo. */
    private void fichierAvecUnProgramme() {
        when(lecteur.lire(any())).thenReturn(new ContenuPlanBrut(
                List.of(new LignePlanBrute(2, "Programme", "P01", null, "Production animale", null, "a.diallo")),
                List.of(), List.of()));
    }

    private static PlanVersionEntity version(EtatPlanVersion etat, LocalDate dateEffet) {
        return PlanVersionEntity.builder().id(UUID.randomUUID()).numero(1L).referenceSignature("DG/2026/100")
                .dateSignature(LocalDate.of(2026, 11, 2)).dateEffet(dateEffet).etat(etat).soumisPar(CHEF_BUDGET)
                .soumisLe(HORLOGE.instant()).build();
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    // ─── Soumission ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Soumission d'une version signée")
    class Soumission {

        @Test
        @DisplayName("un plan valide : pièces archivées, version soumise avec ses compteurs, demande au maker-checker")
        void soumet() {
            fichierAvecUnProgramme();
            connecte(CHEF_BUDGET);
            UUID pdfId = UUID.randomUUID();
            UUID xlsxId = UUID.randomUUID();
            when(ged.archiverPieceMetier(any(), eq("pdf"), anyString(), any(), anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(DocumentGedEntity.builder().id(pdfId).nomFichier("plan-signe.pdf").build());
            when(ged.archiverPieceMetier(any(), eq("xlsx"), anyString(), any(), anyString(), anyString(), anyString(), anyInt()))
                    .thenReturn(DocumentGedEntity.builder().id(xlsxId).nomFichier("plan.xlsx").build());
            UUID demandeId = UUID.randomUUID();
            when(workflowService.submitChange(eq(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION), anyString(), any(),
                    eq(MakerCheckerOperationType.CREATE))).thenReturn(demandeId);

            SubmissionOutput accuse = adapter.initImporter(import_(PREMIER_JANVIER));

            ArgumentCaptor<PlanVersionEntity> ecrite = ArgumentCaptor.forClass(PlanVersionEntity.class);
            verify(versionRepository).saveAndFlush(ecrite.capture());
            PlanVersionEntity version = ecrite.getValue();
            assertEquals(new SubmissionOutput(demandeId, version.getId()), accuse);
            assertEquals("DG/2026/118", version.getReferenceSignature());
            assertEquals(EtatPlanVersion.SOUMISE, version.getEtat());
            assertEquals(PREMIER_JANVIER, version.getDateEffet());
            assertEquals(pdfId, version.getDocumentSigneId());
            assertEquals(xlsxId, version.getFichierImportId());
            assertEquals(1, version.getNbCrees());
            assertEquals(CHEF_BUDGET, version.getSoumisPar());
            assertEquals(demandeId, version.getDemandeId());
            verify(ged).archiverPieceMetier(any(), eq("pdf"), eq("BUDGET_PLAN_CODIFICATION"), eq(version.getId()),
                    eq("PLAN_CODIFICATION_SIGNE"), anyString(), anyString(), eq(10));
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION,
                    version.getId().toString(), new ImportPlanEvent(version.getId()).versCharge(),
                    MakerCheckerOperationType.CREATE);
        }

        @Test
        @DisplayName("référence, dates et PDF manquants : tous signalés d'un coup")
        void signatureIncomplete() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initImporter(
                    new ImporterPlanInput(classeur(), null, "  ", null, null)));

            assertCode("PLAN_SIGNATURE_INCOMPLETE", e);
            assertEquals(List.of("reference", "dateSignature", "dateEffet", "document"),
                    e.getDetails().get("champsManquants"));
            verifyNoInteractions(ged, workflowService);
        }

        @Test
        @DisplayName("une signature datée de demain est refusée")
        void signatureFuture() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initImporter(
                    new ImporterPlanInput(classeur(), pdf(), "DG/2026/118", AUJOURDHUI.plusDays(1), PREMIER_JANVIER)));

            assertCode("PLAN_DATE_SIGNATURE_FUTURE", e);
        }

        @Test
        @DisplayName("une pièce signée qui n'est pas un PDF est refusée")
        void pasUnPdf() {
            MultipartFile image = new MockMultipartFile("document", "plan.png", "image/png", new byte[]{(byte) 0x89, 'P', 'N', 'G', 1});

            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initImporter(
                    new ImporterPlanInput(classeur(), image, "DG/2026/118", AUJOURDHUI, PREMIER_JANVIER)));

            assertCode("PLAN_PAS_PDF", e);
        }

        @Test
        @DisplayName("sans classeur, rien à importer")
        void sansClasseur() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initImporter(
                    new ImporterPlanInput(null, pdf(), "DG/2026/118", AUJOURDHUI, PREMIER_JANVIER)));

            assertCode("FICHIER_OBLIGATOIRE", e);
        }

        @Test
        @DisplayName("une version prend effet après la dernière validée ; à la même date seulement si elle n'est pas en vigueur")
        void dateEffetAnterieure() {
            PlanVersionEntity enVigueur = version(EtatPlanVersion.VALIDEE, LocalDate.of(2026, 1, 1));
            when(versionRepository.findFirstByEtatOrderByDateEffetDesc(EtatPlanVersion.VALIDEE))
                    .thenReturn(Optional.of(enVigueur));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initImporter(import_(LocalDate.of(2026, 1, 1))));

            assertCode("PLAN_DATE_EFFET_ANTERIEURE", e);
            assertEquals("2026-01-01", e.getDetails().get("dateEffetMin"));
            verifyNoInteractions(ged);
        }

        @Test
        @DisplayName("une seule version attend sa validation ; celle dont la demande a expiré est close d'abord")
        void uneSeuleVersionEnAttente() {
            PlanVersionEntity expiree = version(EtatPlanVersion.SOUMISE, PREMIER_JANVIER);
            PlanVersionEntity enAttente = version(EtatPlanVersion.SOUMISE, PREMIER_JANVIER);
            when(versionRepository.findByEtat(EtatPlanVersion.SOUMISE))
                    .thenReturn(List.of(expiree, enAttente), List.of(enAttente));
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(expiree.getId().toString(),
                    MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder()
                            .expiredAt(HORLOGE.instant().minus(1, ChronoUnit.DAYS)).build()));
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(enAttente.getId().toString(),
                    MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder()
                            .expiredAt(HORLOGE.instant().plus(5, ChronoUnit.DAYS)).build()));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initImporter(import_(PREMIER_JANVIER)));

            assertCode("PLAN_DEMANDE_EN_ATTENTE", e);
            assertEquals(EtatPlanVersion.REJETEE, expiree.getEtat());
            assertEquals("Demande expirée sans décision.", expiree.getMotifRejet());
            assertEquals(EtatPlanVersion.SOUMISE, enAttente.getEtat());
        }

        @Test
        @DisplayName("pas d'import tant qu'une demande attend sur un élément de la nomenclature")
        void nomenclatureEnAttente() {
            when(demandeRepository.findAllByEntityNameAndStatus(eq(MakerCheckerEntityName.BUDGET_NOMENCLATURE),
                    eq(MakerCheckerStatus.PENDING), any()))
                    .thenReturn(new PageImpl<>(List.of(MakerCheckerRequestEntity.builder()
                            .entityPk(UUID.randomUUID().toString())
                            .payload(Map.of("operation", "CREER", "code", "P07"))
                            .build())));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initImporter(import_(PREMIER_JANVIER)));

            assertCode("NOMENCLATURE_DEMANDES_EN_ATTENTE", e);
            assertEquals(List.of("P07"), e.getDetails().get("codes"));
        }

        @Test
        @DisplayName("un fichier en erreur : 400 avec le rapport, rien d'écrit ni d'archivé")
        void fichierEnErreur() {
            when(lecteur.lire(any())).thenReturn(new ContenuPlanBrut(
                    List.of(new LignePlanBrute(2, "Programme", "P01", null, "Production animale", null, null)),
                    List.of(), List.of()));

            RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                    () -> adapter.initImporter(import_(PREMIER_JANVIER)));

            assertCode("PLAN_EN_ERREUR", e);
            RapportPlanOutput rapport = (RapportPlanOutput) e.getDetails().get("rapport");
            assertEquals("RESPONSABLE_OBLIGATOIRE", rapport.erreurs().get(0).code());
            verifyNoInteractions(ged, workflowService);
            verify(versionRepository, never()).saveAndFlush(any());
        }
    }

    // ─── Décision ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("Décision")
    class Decision {

        private PlanVersionEntity version;
        private MakerCheckerRequestEntity demande;

        @BeforeEach
        void versionSoumise() {
            version = version(EtatPlanVersion.SOUMISE, PREMIER_JANVIER);
            demande = MakerCheckerRequestEntity.builder()
                    .id(UUID.randomUUID())
                    .entityName(MakerCheckerEntityName.BUDGET_PLAN_CODIFICATION)
                    .entityPk(version.getId().toString())
                    .makerId(CHEF_BUDGET)
                    .status(MakerCheckerStatus.PENDING)
                    .payload(new ImportPlanEvent(version.getId()).versCharge())
                    .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                    .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS))
                    .build();
            version.setDemandeId(demande.getId());
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            lenient().when(versionRepository.findById(version.getId())).thenReturn(Optional.of(version));
            connecte(VALIDATEUR);
        }

        /** Instantané : P01, confié à a.diallo ; écarts lus par le validateur : sa création. */
        private void instantaneEtEcartsDuRapport() {
            when(instantaneRepository.findByVersionIdOrderByLigneFichierAsc(version.getId())).thenReturn(List.of(
                    PlanVersionElementEntity.builder().id(UUID.randomUUID()).versionId(version.getId()).code("P01")
                            .niveau(NiveauProgrammatique.PROGRAMME).libelle("Production animale")
                            .responsableId(DIALLO).responsableLogin("a.diallo").ligneFichier(2).build()));
            lenient().when(ecartRepository.findByVersionIdOrderByRangAsc(version.getId())).thenReturn(List.of(
                    PlanVersionEcartEntity.builder().id(UUID.randomUUID()).versionId(version.getId()).rang(0)
                            .type(TypeEcart.CREATION).code("P01").niveau(NiveauProgrammatique.PROGRAMME)
                            .libelle("Production animale").build()));
        }

        private void accepter() {
            adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));
        }

        @Test
        @DisplayName("un rejet motivé clôt la version, sans toucher à la nomenclature")
        void rejet() {
            adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.REJECTED, " Mauvaise date d'effet "));

            assertEquals(EtatPlanVersion.REJETEE, version.getEtat());
            assertEquals("Mauvaise date d'effet", version.getMotifRejet());
            assertEquals(VALIDATEUR, version.getValidePar());
            verifyNoInteractions(elementRepository);
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.REJECTED, " Mauvaise date d'effet ", VALIDATEUR);
        }

        @Test
        @DisplayName("une validation crée les éléments, passe la version VALIDEE ; au 1er janvier à venir, aucun retrait n'est appliqué")
        void validation() {
            instantaneEtEcartsDuRapport();
            when(utilisateurRepository.findAllById(any())).thenReturn(List.of(diallo(true)));
            when(elementRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            accepter();

            ArgumentCaptor<ElementProgrammatiqueEntity> cree = ArgumentCaptor.forClass(ElementProgrammatiqueEntity.class);
            verify(elementRepository).save(cree.capture());
            assertNotNull(cree.getValue().getId());
            assertEquals(DIALLO, cree.getValue().getResponsableId());
            assertEquals(CHEF_BUDGET, cree.getValue().getCreePar());
            assertEquals(VALIDATEUR, cree.getValue().getValidePar());
            assertEquals(EtatPlanVersion.VALIDEE, version.getEtat());
            verify(retraits, never()).appliquerEchus();
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
        }

        @Test
        @DisplayName("une version déjà en vigueur à sa validation applique aussitôt ses retraits")
        void validationEnVigueur() {
            version.setDateEffet(AUJOURDHUI);
            instantaneEtEcartsDuRapport();
            when(utilisateurRepository.findAllById(any())).thenReturn(List.of(diallo(true)));
            when(elementRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            accepter();

            verify(retraits).appliquerEchus();
        }

        @Test
        @DisplayName("un responsable désactivé depuis l'import bloque la validation")
        void responsableInactif() {
            instantaneEtEcartsDuRapport();
            when(utilisateurRepository.findAllById(any())).thenReturn(List.of(diallo(false)));

            ConflitMetierException e = assertThrows(ConflitMetierException.class, this::accepter);

            assertCode("RESPONSABLE_INACTIF", e);
            assertEquals(List.of("P01 (a.diallo)"), e.getDetails().get("elements"));
            assertEquals(EtatPlanVersion.SOUMISE, version.getEtat());
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("une nomenclature changée depuis l'import : les écarts lus ne sont plus les vrais, validation refusée")
        void planModifieEntreTemps() {
            instantaneEtEcartsDuRapport();
            when(utilisateurRepository.findAllById(any())).thenReturn(List.of(diallo(true)));
            // P01 a été créé à la main entre-temps : il n'y a plus rien à créer.
            when(elementRepository.findAll(any(Sort.class))).thenReturn(List.of(
                    ElementProgrammatiqueEntity.builder().id(UUID.randomUUID()).code("P01")
                            .niveau(NiveauProgrammatique.PROGRAMME).libelle("Production animale")
                            .responsableId(DIALLO).actif(true).build()));

            ConflitMetierException e = assertThrows(ConflitMetierException.class, this::accepter);

            assertCode("PLAN_MODIFIE_ENTRE_TEMPS", e);
            assertTrue(e.getMessage().startsWith("La nomenclature a changé depuis l'import"));
            verify(elementRepository, never()).save(any());
        }

        @Test
        @DisplayName("l'auteur de l'import ne le valide pas lui-même")
        void quatreYeux() {
            connecte(CHEF_BUDGET);

            ConflitMetierException e = assertThrows(ConflitMetierException.class, this::accepter);

            assertCode("VALIDATEUR_EST_AUTEUR", e);
        }
    }

    // ─── Écarts à l'écran ───────────────────────────────────────────────────

    @Nested
    @DisplayName("Responsable nommé dans les écarts (#290)")
    class ResponsableNomme {

        private final PlanVersionEntity version = version(EtatPlanVersion.SOUMISE, PREMIER_JANVIER);

        /** Écarts d'une version, tels que l'écran les lit, à partir d'un champ conservé en base. */
        private List<ChampModifie> lus(ChampEcart... conserves) {
            when(versionRepository.findById(version.getId())).thenReturn(Optional.of(version));
            when(ecartRepository.findByVersionId(eq(version.getId()), any())).thenReturn(new PageImpl<>(List.of(
                    PlanVersionEcartEntity.builder().id(UUID.randomUUID()).versionId(version.getId()).rang(0)
                            .type(TypeEcart.MODIFICATION).code("P01").niveau(NiveauProgrammatique.PROGRAMME)
                            .libelle("Production animale").champs(new ArrayList<>(List.of(conserves))).build()),
                    PageRequest.of(0, 20), 1));
            return adapter.ecarts(new EcartsPlanInput(version.getId(), null, PageRequest.of(0, 20)))
                    .content().get(0).champs();
        }

        @Test
        @DisplayName("le compte connu est nommé, le compte supprimé garde son identifiant")
        void nomme() {
            when(utilisateurRepository.findByUsernameIn(Set.of("parti", "a.diallo"))).thenReturn(List.of(diallo(true)));

            assertEquals(List.of(new ChampModifie("responsable", "parti", "Awa Diallo (a.diallo)")),
                    lus(new ChampEcart("responsable", "parti", "a.diallo")));
        }

        @Test
        @DisplayName("un responsable retiré : la valeur d'arrivée reste vide")
        void retire() {
            when(utilisateurRepository.findByUsernameIn(Set.of("a.diallo"))).thenReturn(List.of(diallo(true)));

            assertEquals(List.of(new ChampModifie("responsable", "Awa Diallo (a.diallo)", null)),
                    lus(new ChampEcart("responsable", "a.diallo", null)));
        }

        @Test
        @DisplayName("un libellé égal à un identifiant n'est pas touché, et aucun compte n'est lu")
        void autresChamps() {
            assertEquals(List.of(new ChampModifie("libelle", "a.diallo", "Production")),
                    lus(new ChampEcart("libelle", "a.diallo", "Production")));
            verify(utilisateurRepository, never()).findByUsernameIn(any());
        }
    }
}
