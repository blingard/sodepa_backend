package com.sodepa.erp.budgetaire.exercice;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DemandeBudgetaireOutput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.exercice.application.inputs.ApprouverExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DocumentExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.regles.RegleCreationExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.event.ApprobationCaEvent;
import com.sodepa.erp.budgetaire.exercice.infrastructure.event.CreationExerciceEvent;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.SignalementDoublon;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerOperationType;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import com.sodepa.erp.workflow.application.creation.ControleCreation;
import com.sodepa.erp.workflow.infrastructure.repo.WorkflowOperationEnAttenteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Règles de US-BUD-101 « Créer un exercice budgétaire ».
 *
 * <p>
 * Tests sur simulacres : ils fixent les règles de l'adaptateur (droits,
 * doublons, quatre yeux, dates fixées par le serveur). La contrainte
 * d'unicité en base et le circuit réel se vérifient sur l'API démarrée.
 * </p>
 */
@ExtendWith(MockitoExtension.class)
class ExerciceBudgetaireAdapterTest {

    /** « Aujourd'hui » : 23 novembre 2026, à Douala. */
    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneId.of("Africa/Douala"));

    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    @Mock private ExerciceBudgetaireRepository exerciceRepository;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private UserRepository utilisateurRepository;
    @Mock private LigneBudgetaireRepository ligneRepository;
    @Mock private DocumentGedRepository documentRepository;
    @Mock private GedService ged;
    @Mock private ChronogrammeCampagne chronogramme;
    @Mock private WorkflowOperationEnAttenteRepository saisies;

    private ExerciceBudgetaireAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new ExerciceBudgetaireAdapter(exerciceRepository, ligneRepository, documentRepository, ged,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE), utilsService, HORLOGE,
                new ControleCreation(demandeRepository, saisies), new RegleCreationExercice(exerciceRepository, HORLOGE),
                chronogramme);
    }

    private void connecte(String userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    @Nested
    @DisplayName("Demande de création")
    class Soumission {

        @Test
        @DisplayName("Création d'un exercice : la demande part au maker-checker avec la seule année")
        void soumetLaCreation() {
            UUID demandeId = UUID.randomUUID();
            UUID exerciceId = ExerciceBudgetaireAdapter.identifiantPour(2027);
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    exerciceId.toString(), MakerCheckerEntityName.BUDGET_EXERCICE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of());
            when(workflowService.submitChange(MakerCheckerEntityName.BUDGET_EXERCICE, exerciceId.toString(),
                    Map.of("annee", 2027), MakerCheckerOperationType.CREATE, null, new SignalementDoublon("2027", null, List.of())))
                    .thenReturn(demandeId);

            SubmissionOutput accuse = adapter.initCreer(new CreerExerciceInput(2027));

            assertEquals(new SubmissionOutput(demandeId, exerciceId), accuse);
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_EXERCICE);
            verify(exerciceRepository, never()).save(any());
        }

        @Test
        @DisplayName("Exercice en double : doublon certain, 409 sous l'année")
        void refuseUnExerciceExistant() {
            when(exerciceRepository.memeAnnee("2027")).thenReturn(List.<Object[]>of(
                    new Object[]{ExerciceBudgetaireAdapter.identifiantPour(2027).toString(), "Exercice 2027"}));

            CreationContesteeException e = assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(2027)));

            assertCode(Constat.DOUBLON_CERTAIN, e);
            assertEquals(409, e.getStatus().value());
            assertEquals("annee", e.getVerification().constats().getFirst().champ());
            assertEquals("Année de l'exercice identique à une fiche existante : la création est impossible.",
                    e.getMessage());
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Une demande en attente portant la même année : doublon certain, même avec un motif")
        void refuseUneDemandeEnAttenteDeMemeCle() {
            when(demandeRepository.creationsEnAttenteAvecCle(RegleCreationExercice.TYPE, "2027"))
                    .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), UUID.randomUUID()}));

            CreationContesteeException e = assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(2027)));

            assertCode(Constat.DOUBLON_CERTAIN, e);
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("La vérification rend les constats sans rien écrire")
        void verifierCreationNEcritRien() {
            when(exerciceRepository.memeAnnee("2027")).thenReturn(List.<Object[]>of(
                    new Object[]{ExerciceBudgetaireAdapter.identifiantPour(2027).toString(), "Exercice 2027"}));

            VerificationCreation verification = adapter.verifierCreation(new CreerExerciceInput(2027));

            assertEquals(List.of(Constat.DOUBLON_CERTAIN),
                    verification.constats().stream().map(Constat::code).toList());
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_EXERCICE);
            verifyNoInteractions(workflowService);
            verify(exerciceRepository, never()).save(any());
            verify(exerciceRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Une demande en attente pour la même année bloque la seconde")
        void refuseUneSecondeDemandeEnAttente() {
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    anyString(), eq(MakerCheckerEntityName.BUDGET_EXERCICE), eq(MakerCheckerStatus.PENDING)))
                    .thenReturn(List.of(demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS))));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(2027)));

            assertCode("EXERCICE_DEMANDE_EN_ATTENTE", e);
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Une demande expirée mais restée en attente ne bloque pas")
        void ignoreUneDemandeExpiree() {
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    anyString(), eq(MakerCheckerEntityName.BUDGET_EXERCICE), eq(MakerCheckerStatus.PENDING)))
                    .thenReturn(List.of(demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().minus(1, ChronoUnit.DAYS))));
            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any()))
                    .thenReturn(UUID.randomUUID());

            adapter.initCreer(new CreerExerciceInput(2027));

            verify(workflowService).submitChange(any(), anyString(), any(), eq(MakerCheckerOperationType.CREATE),
                    any(), any());
        }

        @Test
        @DisplayName("Année absente, ancienne ou au-delà de N+1 : 400")
        void refuseUneAnneeHorsBornes() {
            assertCode("ANNEE_OBLIGATOIRE", assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(null))));
            CreationContesteeException e = assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(2028)));
            assertCode("ANNEE_HORS_BORNES", e);
            assertEquals(400, e.getStatus().value());
            assertEquals("annee", e.getVerification().constats().getFirst().champ());
            assertCode("ANNEE_HORS_BORNES", assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(new CreerExerciceInput(1999))));
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Sans habilitation : refus avant toute lecture")
        void refuseSansHabilitation() {
            doThrow(new AccesRefuseException("Habilitation requise"))
                    .when(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_EXERCICE);

            assertThrows(AccesRefuseException.class, () -> adapter.initCreer(new CreerExerciceInput(2027)));

            verifyNoInteractions(exerciceRepository, demandeRepository, workflowService);
        }
    }

    @Nested
    @DisplayName("Décision sur la demande")
    class Decision {

        @Test
        @DisplayName("Validée par un second utilisateur : exercice en préparation, du 01/01 au 31/12")
        void creeLExerciceALaValidation() {
            MakerCheckerRequestEntity demande = demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);

            adapter.decider(new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

            ArgumentCaptor<ExerciceBudgetaireEntity> cree = ArgumentCaptor.forClass(ExerciceBudgetaireEntity.class);
            verify(exerciceRepository).saveAndFlush(cree.capture());
            ExerciceBudgetaireEntity exercice = cree.getValue();
            assertEquals(2027, exercice.getAnnee());
            assertEquals(EtatExercice.EN_PREPARATION, exercice.getEtat());
            assertEquals(LocalDate.of(2027, 1, 1), exercice.getDateDebut());
            assertEquals(LocalDate.of(2027, 12, 31), exercice.getDateFin());
            assertEquals(UUID.fromString(demande.getEntityPk()), exercice.getId());
            assertEquals(CHEF_BUDGET, exercice.getCreePar());
            assertEquals(VALIDATEUR, exercice.getValidePar());
            assertEquals(demande.getId(), exercice.getDemandeCreationId());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
        }

        @Test
        @DisplayName("L'auteur ne valide pas sa propre demande")
        void refuseLAuteurCommeValidateur() {
            MakerCheckerRequestEntity demande = demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(CHEF_BUDGET);

            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null)));

            assertCode("VALIDATEUR_EST_AUTEUR", e);
            verify(exerciceRepository, never()).saveAndFlush(any());
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("Demande déjà tranchée : 409")
        void refuseUneDemandeDejaTranchee() {
            MakerCheckerRequestEntity demande = demande(CHEF_BUDGET, MakerCheckerStatus.ACCEPTED, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));

            assertCode("DEMANDE_DEJA_TRANCHEE", assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null))));
        }

        @Test
        @DisplayName("Demande inconnue ou d'un autre domaine : 404")
        void refuseUneDemandeEtrangere() {
            MakerCheckerRequestEntity autre = demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            autre.setEntityName(MakerCheckerEntityName.JOURNAL);
            when(demandeRepository.findById(autre.getId())).thenReturn(Optional.of(autre));
            UUID inconnue = UUID.randomUUID();
            when(demandeRepository.findById(inconnue)).thenReturn(Optional.empty());

            assertThrows(RessourceIntrouvableException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(autre.getId(), MakerCheckerStatus.ACCEPTED, null)));
            assertThrows(RessourceIntrouvableException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(inconnue, MakerCheckerStatus.ACCEPTED, null)));
        }

        @Test
        @DisplayName("Rejet : motif obligatoire, aucun exercice créé")
        void rejetteAvecMotif() {
            MakerCheckerRequestEntity demande = demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));

            assertCode("MOTIF_OBLIGATOIRE", assertThrows(RequeteInvalideException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.REJECTED, " "))));

            connecte(VALIDATEUR);
            adapter.decider(new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.REJECTED, "Année erronée"));

            verify(exerciceRepository, never()).saveAndFlush(any());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.REJECTED, "Année erronée", VALIDATEUR);
        }

        @Test
        @DisplayName("Validation concurrente : l'exercice créé entre-temps donne 409, pas 500")
        void refuseUnDoublonALaValidation() {
            MakerCheckerRequestEntity demande = demande(CHEF_BUDGET, MakerCheckerStatus.PENDING, HORLOGE.instant().plus(10, ChronoUnit.DAYS));
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);
            when(exerciceRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("uk_budget_exercice_annee"));

            assertCode("EXERCICE_EXISTANT", assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null))));
            verify(workflowService, never()).update(any(), any(), any(), any());
        }
    }

    @Test
    @DisplayName("Liste : du plus récent au plus ancien, 100 lignes au plus")
    void listeParAnneeDecroissante() {
        Page<ExerciceBudgetaireEntity> vide = new PageImpl<>(List.of(), PageRequest.of(0, 100), 0);
        when(exerciceRepository.findAll(any(Pageable.class))).thenReturn(vide);

        adapter.lister(PageRequest.of(0, 5000));

        ArgumentCaptor<Pageable> page = ArgumentCaptor.forClass(Pageable.class);
        verify(exerciceRepository).findAll(page.capture());
        assertEquals(100, page.getValue().getPageSize());
        assertEquals(Sort.by(Sort.Direction.DESC, "annee"), page.getValue().getSort());
        verify(utilsService).hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);
    }

    private static MakerCheckerRequestEntity demande(String auteur, MakerCheckerStatus statut, Instant expiration) {
        return MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID())
                .entityName(MakerCheckerEntityName.BUDGET_EXERCICE)
                .entityPk(ExerciceBudgetaireAdapter.identifiantPour(2027).toString())
                .makerId(auteur)
                .status(statut)
                .payload(Map.of("annee", 2027))
                .checkerOperationType(MakerCheckerOperationType.CREATE)
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(expiration)
                .build();
    }

    @Nested
    @DisplayName("Demandes en attente")
    class DemandesEnAttente {

        @Test
        @DisplayName("Création : l'exercice qui naîtra, en préparation, du 1er janvier au 31 décembre")
        void montreLExercicePropose() {
            UUID exerciceId = ExerciceBudgetaireAdapter.identifiantPour(2027);
            MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder()
                    .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BUDGET_EXERCICE)
                    .entityPk(exerciceId.toString()).makerId(CHEF_BUDGET).status(MakerCheckerStatus.PENDING)
                    .payload(new CreationExerciceEvent(2027).versCharge())
                    .checkerOperationType(MakerCheckerOperationType.CREATE)
                    .createdAt(HORLOGE.instant()).expiredAt(HORLOGE.instant().plusSeconds(86_400)).build();
            connecte(VALIDATEUR);
            when(demandeRepository.findAllByEntityNameAndStatusAndMakerIdNot(eq(MakerCheckerEntityName.BUDGET_EXERCICE),
                    eq(MakerCheckerStatus.PENDING), eq(VALIDATEUR), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(demande), PageRequest.of(0, 20), 1));

            DemandeBudgetaireOutput<ExerciceBudgetaireOutput> d =
                    adapter.demandesEnAttente(PageRequest.of(0, 20)).content().getFirst();

            assertEquals(OperationReferentiel.CREER, d.operation());
            assertNull(d.actuel());
            assertEquals(exerciceId, d.proposition().id());
            assertEquals(2027, d.proposition().annee());
            assertEquals(EtatExercice.EN_PREPARATION, d.proposition().etat());
            assertEquals(LocalDate.of(2027, 1, 1), d.proposition().dateDebut());
            assertEquals(LocalDate.of(2027, 12, 31), d.proposition().dateFin());
            assertEquals(CHEF_BUDGET, d.proposition().creePar());
            assertNull(d.proposition().validePar());
        }
    }

    // ─── US-BUD-102 : approbation du Conseil d'Administration ──────────────

    private static final UUID EXERCICE_2027 = ExerciceBudgetaireAdapter.identifiantPour(2027);
    private static final UUID DOCUMENT = UUID.fromString("33333333-3333-3333-3333-333333333333");
    /** Date de résolution plausible avant le 23/11/2026 (la story cite le 15/12/2026, postérieur à l'horloge). */
    private static final LocalDate DATE_RESOLUTION = LocalDate.of(2026, 11, 15);
    private static final byte[] PDF = "%PDF-1.7\nrésolution signée".getBytes(java.nio.charset.StandardCharsets.UTF_8);

    private static MockMultipartFile resolution(byte[] contenu) {
        return new MockMultipartFile("document", "RES-CA-2026-12.pdf", "application/pdf", contenu);
    }

    private static ApprouverExerciceInput approbation(String reference, LocalDate date, MultipartFile document) {
        return new ApprouverExerciceInput(2027, reference, date, document);
    }

    private static ExerciceBudgetaireEntity exercice(EtatExercice etat) {
        return ExerciceBudgetaireEntity.builder().id(EXERCICE_2027).annee(2027).etat(etat)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31))
                .creePar(CHEF_BUDGET).creeLe(HORLOGE.instant()).validePar(VALIDATEUR).valideLe(HORLOGE.instant())
                .version(0L).build();
    }

    private static MakerCheckerRequestEntity demandeApprobation(String auteur) {
        return MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID())
                .entityName(MakerCheckerEntityName.BUDGET_EXERCICE)
                .entityPk(EXERCICE_2027.toString())
                .makerId(auteur)
                .status(MakerCheckerStatus.PENDING)
                .payload(new ApprobationCaEvent("RES-CA-2026-12", DATE_RESOLUTION, DOCUMENT, "RES-CA-2026-12.pdf")
                        .versCharge())
                .checkerOperationType(MakerCheckerOperationType.UPDATE)
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS))
                .build();
    }

    @Nested
    @DisplayName("Approbation du CA : soumission")
    class SoumissionApprobation {

        @Test
        @DisplayName("Résolution RES-CA-2026-12 : archivée dans la GED, liée à l'exercice, puis soumise au maker-checker")
        void archiveEtSoumet() {
            MockMultipartFile fichier = resolution(PDF);
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.EN_PREPARATION)));
            when(ligneRepository.existsByExerciceId(EXERCICE_2027)).thenReturn(true);
            when(ged.archiverPieceMetier(eq(fichier), eq("pdf"), eq("BUDGET_EXERCICE"), eq(EXERCICE_2027), eq("RESOLUTION_CA"),
                    anyString(), anyString(), eq(10)))
                    .thenReturn(DocumentGedEntity.builder().id(DOCUMENT).nomFichier("RES-CA-2026-12.pdf").build());
            UUID demandeId = UUID.randomUUID();
            when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(demandeId);

            SubmissionOutput accuse = adapter.initApprouver(approbation("  RES-CA-2026-12 ", DATE_RESOLUTION, fichier));

            assertEquals(new SubmissionOutput(demandeId, EXERCICE_2027), accuse);
            verify(utilsService).hasPermission(Permissions.INIT_APPROUVER_BUDGET_EXERCICE);
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_EXERCICE, EXERCICE_2027.toString(),
                    Map.of("operation", "APPROBATION_CA", "reference", "RES-CA-2026-12",
                            "dateResolution", "2026-11-15", "documentId", DOCUMENT.toString(),
                            "fichier", "RES-CA-2026-12.pdf"),
                    MakerCheckerOperationType.UPDATE);
            verify(exerciceRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Sans numéro ni date ni document : refusée, les champs manquants signalés, rien d'archivé")
        void signaleLesChampsManquants() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                    () -> adapter.initApprouver(approbation(" ", null, null)));

            assertCode("RESOLUTION_INCOMPLETE", e);
            assertEquals(List.of("reference", "dateResolution", "document"), e.getDetails().get("champsManquants"));
            verifyNoInteractions(ged, workflowService, exerciceRepository);
        }

        @Test
        @DisplayName("Document vide ou qui n'est pas un PDF, numéro trop long : 400")
        void refuseUnDocumentOuUnNumeroInvalide() {
            assertEquals(List.of("document"), assertThrows(RequeteInvalideException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(new byte[0]))))
                    .getDetails().get("champsManquants"));
            assertCode("RESOLUTION_PAS_PDF", assertThrows(RequeteInvalideException.class, () -> adapter.initApprouver(
                    approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution("<html>".getBytes())))));
            assertCode("RESOLUTION_REFERENCE_TROP_LONGUE", assertThrows(RequeteInvalideException.class,
                    () -> adapter.initApprouver(approbation("R".repeat(51), DATE_RESOLUTION, resolution(PDF)))));
            verifyNoInteractions(ged, workflowService);
        }

        @Test
        @DisplayName("Date future, ou hors de N-1 et N : 400")
        void refuseUneDateImplausible() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.EN_PREPARATION)));

            assertCode("RESOLUTION_DATE_FUTURE", assertThrows(RequeteInvalideException.class, () -> adapter.initApprouver(
                    approbation("RES-CA-2026-12", LocalDate.of(2026, 12, 15), resolution(PDF)))));
            assertCode("RESOLUTION_DATE_HORS_PERIODE", assertThrows(RequeteInvalideException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2025-03", LocalDate.of(2025, 6, 30), resolution(PDF)))));
            verifyNoInteractions(ged, workflowService);
        }

        @Test
        @DisplayName("Exercice inconnu : 404 ; déjà approuvé ou sans ligne : 409, rien d'archivé")
        void refuseUnExerciceQuiNePeutPasEtreApprouve() {
            assertThrows(RessourceIntrouvableException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(PDF))));

            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            assertCode("EXERCICE_PAS_EN_PREPARATION", assertThrows(ConflitMetierException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(PDF)))));

            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.EN_PREPARATION)));
            when(ligneRepository.existsByExerciceId(EXERCICE_2027)).thenReturn(false);
            assertCode("BUDGET_SANS_LIGNE", assertThrows(ConflitMetierException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(PDF)))));
            verifyNoInteractions(ged, workflowService);
        }

        @Test
        @DisplayName("Une approbation déjà en attente bloque la seconde, avant tout archivage")
        void refuseUneSecondeApprobation() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.EN_PREPARATION)));
            when(ligneRepository.existsByExerciceId(EXERCICE_2027)).thenReturn(true);
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    EXERCICE_2027.toString(), MakerCheckerEntityName.BUDGET_EXERCICE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(demandeApprobation(CHEF_BUDGET)));

            assertCode("EXERCICE_DEMANDE_EN_ATTENTE", assertThrows(ConflitMetierException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(PDF)))));
            verifyNoInteractions(ged, workflowService);
        }

        @Test
        @DisplayName("Sans habilitation : refus avant toute lecture")
        void refuseSansHabilitation() {
            doThrow(new AccesRefuseException("Habilitation requise"))
                    .when(utilsService).hasPermission(Permissions.INIT_APPROUVER_BUDGET_EXERCICE);

            assertThrows(AccesRefuseException.class,
                    () -> adapter.initApprouver(approbation("RES-CA-2026-12", DATE_RESOLUTION, resolution(PDF))));
            verifyNoInteractions(exerciceRepository, ged, workflowService);
        }
    }

    @Nested
    @DisplayName("Approbation du CA : décision")
    class DecisionApprobation {

        @Test
        @DisplayName("Validée par un second utilisateur : exercice « approuvé CA », avec sa résolution et ses deux acteurs")
        void approuveALaValidation() {
            MakerCheckerRequestEntity demande = demandeApprobation(CHEF_BUDGET);
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);
            ExerciceBudgetaireEntity exercice = exercice(EtatExercice.EN_PREPARATION);
            when(exerciceRepository.findById(EXERCICE_2027)).thenReturn(Optional.of(exercice));
            when(ligneRepository.existsByExerciceId(EXERCICE_2027)).thenReturn(true);

            adapter.decider(new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

            verify(exerciceRepository).saveAndFlush(exercice);
            assertEquals(EtatExercice.APPROUVE_CA, exercice.getEtat());
            assertEquals("RES-CA-2026-12", exercice.getResolutionCaReference());
            assertEquals(DATE_RESOLUTION, exercice.getResolutionCaDate());
            assertEquals(DOCUMENT, exercice.getResolutionCaDocumentId());
            assertEquals("RES-CA-2026-12.pdf", exercice.getResolutionCaFichier());
            assertEquals(demande.getId(), exercice.getDemandeApprobationId());
            assertEquals(CHEF_BUDGET, exercice.getApprobationSoumisePar());
            assertEquals(VALIDATEUR, exercice.getApprobationValideePar());
            assertEquals(HORLOGE.instant(), exercice.getApprobationValideeLe());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
        }

        @Test
        @DisplayName("Règles rejouées : un exercice approuvé entre-temps, ou vidé de ses lignes, n'est pas réapprouvé")
        void rejoueLesReglesALaValidation() {
            MakerCheckerRequestEntity demande = demandeApprobation(CHEF_BUDGET);
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);
            when(exerciceRepository.findById(EXERCICE_2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));

            assertCode("EXERCICE_PAS_EN_PREPARATION", assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null))));

            when(exerciceRepository.findById(EXERCICE_2027)).thenReturn(Optional.of(exercice(EtatExercice.EN_PREPARATION)));
            when(ligneRepository.existsByExerciceId(EXERCICE_2027)).thenReturn(false);
            assertCode("BUDGET_SANS_LIGNE", assertThrows(ConflitMetierException.class, () -> adapter.decider(
                    new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null))));

            verify(exerciceRepository, never()).saveAndFlush(any());
            verify(workflowService, never()).update(any(), any(), any(), any());
        }

        @Test
        @DisplayName("Rejet motivé : l'exercice reste en préparation")
        void rejetteSansToucherALExercice() {
            MakerCheckerRequestEntity demande = demandeApprobation(CHEF_BUDGET);
            when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
            connecte(VALIDATEUR);

            adapter.decider(new DeciderDemandeExerciceInput(demande.getId(), MakerCheckerStatus.REJECTED,
                    "Résolution non signée"));

            verify(exerciceRepository, never()).saveAndFlush(any());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.REJECTED, "Résolution non signée", VALIDATEUR);
        }

        @Test
        @DisplayName("Demande en attente : l'exercice approuvé proposé, à côté de l'exercice en vigueur, intact")
        void montreLApprobationProposee() {
            MakerCheckerRequestEntity demande = demandeApprobation(CHEF_BUDGET);
            connecte(VALIDATEUR);
            when(demandeRepository.findAllByEntityNameAndStatusAndMakerIdNot(eq(MakerCheckerEntityName.BUDGET_EXERCICE),
                    eq(MakerCheckerStatus.PENDING), eq(VALIDATEUR), any(Pageable.class)))
                    .thenReturn(new PageImpl<>(List.of(demande), PageRequest.of(0, 20), 1));
            ExerciceBudgetaireEntity enVigueur = exercice(EtatExercice.EN_PREPARATION);
            when(exerciceRepository.findById(EXERCICE_2027)).thenReturn(Optional.of(enVigueur));

            DemandeBudgetaireOutput<ExerciceBudgetaireOutput> d =
                    adapter.demandesEnAttente(PageRequest.of(0, 20)).content().getFirst();

            assertEquals(OperationReferentiel.APPROUVER, d.operation());
            assertEquals(EtatExercice.EN_PREPARATION, d.actuel().etat());
            assertNull(d.actuel().resolutionCa());
            assertEquals(EtatExercice.APPROUVE_CA, d.proposition().etat());
            assertEquals("RES-CA-2026-12", d.proposition().resolutionCa().reference());
            assertEquals(DOCUMENT, d.proposition().resolutionCa().documentId());
            assertEquals(CHEF_BUDGET, d.proposition().resolutionCa().soumisePar());
            assertNull(d.proposition().resolutionCa().valideePar());
            assertEquals(EtatExercice.EN_PREPARATION, enVigueur.getEtat());
        }
    }

    @Nested
    @DisplayName("Pièces de l'exercice")
    class Pieces {

        @Test
        @DisplayName("La résolution se télécharge, en PDF quel que soit le type déclaré à l'archivage")
        void telechargeLaResolution() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            DocumentGedEntity document = DocumentGedEntity.builder().id(DOCUMENT).typeEntite("BUDGET_EXERCICE")
                    .entiteId(EXERCICE_2027).nomFichier("RES-CA-2026-12.pdf").contentType("text/html").build();
            when(documentRepository.findById(DOCUMENT)).thenReturn(Optional.of(document));
            when(ged.lireContenu(document)).thenReturn(PDF);

            FichierExport fichier = adapter.document(new DocumentExerciceInput(2027, DOCUMENT));

            assertEquals("RES-CA-2026-12.pdf", fichier.nomFichier());
            assertEquals("application/pdf", fichier.typeMime());
            assertArrayEquals(PDF, fichier.contenu());
            verify(utilsService).hasPermission(Permissions.GET_BUDGET_EXERCICE_INFO);
        }

        @Test
        @DisplayName("Un document de la GED qui n'est pas une pièce de cet exercice : 404, rien n'est lu")
        void refuseUnDocumentEtranger() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            when(documentRepository.findById(DOCUMENT)).thenReturn(Optional.of(DocumentGedEntity.builder()
                    .id(DOCUMENT).typeEntite("BUDGET_EXERCICE").entiteId(UUID.randomUUID()).build()));
            UUID autre = UUID.randomUUID();
            when(documentRepository.findById(autre)).thenReturn(Optional.of(DocumentGedEntity.builder()
                    .id(autre).typeEntite("EMPLOYE").entiteId(EXERCICE_2027).build()));

            assertThrows(RessourceIntrouvableException.class,
                    () -> adapter.document(new DocumentExerciceInput(2027, DOCUMENT)));
            assertThrows(RessourceIntrouvableException.class,
                    () -> adapter.document(new DocumentExerciceInput(2027, autre)));
            verifyNoInteractions(ged);
        }
    }

    @Test
    @DisplayName("Fiche d'un exercice : qui l'a demandé et qui l'a validé, par leur nom (#169)")
    void nomsDesActeurs() {
        ExerciceBudgetaireEntity exercice = exercice(EtatExercice.EN_PREPARATION);
        exercice.setCreePar(CHEF_BUDGET);
        exercice.setValidePar(VALIDATEUR);
        when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice));
        when(utilisateurRepository.findAllById(Set.of(UUID.fromString(CHEF_BUDGET), UUID.fromString(VALIDATEUR))))
                .thenReturn(List.of(
                        UtilisateurEntity.builder().id(UUID.fromString(CHEF_BUDGET)).prenom("Awa").nom("Mbarga").build(),
                        UtilisateurEntity.builder().id(UUID.fromString(VALIDATEUR)).prenom("Paul").nom("Ndzana").build()));

        var fiche = adapter.consulter(2027);

        assertEquals("Awa Mbarga", fiche.creeParNom());
        assertEquals("Paul Ndzana", fiche.valideParNom());
    }
}
