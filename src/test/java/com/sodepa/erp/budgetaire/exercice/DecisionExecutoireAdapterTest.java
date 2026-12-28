package com.sodepa.erp.budgetaire.exercice;

import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.ChronogrammeCampagne;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.DestinatairesCampagne;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.RefusOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.exercice.application.inputs.RendreExecutoireInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.BudgetExecutoireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.DecisionExecutoireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.ged.application.GedService;
import com.sodepa.erp.ged.infrastructure.entities.DocumentGedEntity;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.repo.UserRepository;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.workflow.application.WorkflowService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * Règles de US-BUD-103 « Rendre le budget exécutoire », sur simulacres. Le
 * journal réel, les contraintes du changelog 54.0 et l'atomicité de la
 * transaction se vérifient dans {@code DecisionExecutoireIntegrationTest}.
 */
@ExtendWith(MockitoExtension.class)
class DecisionExecutoireAdapterTest {

    /** « Aujourd'hui » : 23 novembre 2026, à Douala. */
    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final String DG = "33333333-3333-3333-3333-333333333333";
    private static final UUID EXERCICE_2027 = UUID.randomUUID();
    private static final UUID DOCUMENT = UUID.randomUUID();
    private static final UUID OPERATION = UUID.randomUUID();
    private static final LocalDate DATE_RESOLUTION = LocalDate.of(2026, 11, 15);
    private static final LocalDate DATE_DECISION = LocalDate.of(2026, 11, 20);
    private static final byte[] PDF = "%PDF-1.7 décision".getBytes(StandardCharsets.UTF_8);

    @Mock private ExerciceBudgetaireRepository exerciceRepository;
    @Mock private LigneBudgetaireRepository ligneRepository;
    @Mock private GedService ged;
    @Mock private ExecutionBudgetaire execution;
    @Mock private ChronogrammeCampagne chronogramme;
    @Mock private DestinatairesCampagne destinataires;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UserRepository utilisateurRepository;
    @Mock private UtilsService utilsService;

    private DecisionExecutoireAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new DecisionExecutoireAdapter(exerciceRepository, ligneRepository, ged,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository,
                        HORLOGE),
                execution, chronogramme, destinataires, utilsService, HORLOGE);
    }

    private static ExerciceBudgetaireEntity exercice(EtatExercice etat) {
        return ExerciceBudgetaireEntity.builder().id(EXERCICE_2027).annee(2027).etat(etat)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31))
                .resolutionCaReference(etat == EtatExercice.EN_PREPARATION ? null : "RES-CA-2026-12")
                .resolutionCaDate(etat == EtatExercice.EN_PREPARATION ? null : DATE_RESOLUTION)
                .version(1L).build();
    }

    private static LigneBudgetaireEntity ligne(long credit) {
        return LigneBudgetaireEntity.builder().id(UUID.randomUUID()).exerciceId(EXERCICE_2027).creditInitial(credit)
                .build();
    }

    private static MockMultipartFile decision(byte[] contenu) {
        return new MockMultipartFile("document", "DG-2026-087.pdf", "application/pdf", contenu);
    }

    private static RendreExecutoireInput saisie(String reference, LocalDate date) {
        return new RendreExecutoireInput(2027, reference, date, decision(PDF));
    }

    private void connecte() {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "dg", "Directeur Général", DG, Set.of(), "dg@sodepa.cm", Set.of(), "s", "jwt", "iam", Set.of(), false));
    }

    /** Exercice approuvé, lignes données, GED qui archive. */
    private ExerciceBudgetaireEntity pret(List<LigneBudgetaireEntity> lignes) {
        ExerciceBudgetaireEntity exercice = exercice(EtatExercice.APPROUVE_CA);
        when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice));
        when(ligneRepository.dimensionsInactives(EXERCICE_2027)).thenReturn(List.of());
        when(ligneRepository.findByExerciceIdAndCreditInitialGreaterThanOrderById(EXERCICE_2027, 0L)).thenReturn(lignes);
        when(ged.archiverPieceMetier(any(), eq("pdf"), eq("BUDGET_EXERCICE"), eq(EXERCICE_2027), eq("DECISION_EXECUTOIRE"),
                anyString(), anyString(), eq(10)))
                .thenReturn(DocumentGedEntity.builder().id(DOCUMENT).nomFichier("DG-2026-087.pdf").build());
        return exercice;
    }

    private static <T extends ApiException> T refus(Class<T> type, String code, Runnable action) {
        T e = assertThrows(type, action::run);
        assertEquals(code, e.getCode());
        return e;
    }

    @Nested
    @DisplayName("Décision exécutoire")
    class Decision {

        @Test
        @DisplayName("Scénario 1 : l'exercice devient exécutoire, la décision archivée, chaque ligne ouverte à sa date")
        void rendExecutoireEtOuvre() {
            connecte();
            LigneBudgetaireEntity vaccins = ligne(10_000_000L);
            LigneBudgetaireEntity suivi = ligne(2_500_000L);
            ExerciceBudgetaireEntity exercice = pret(List.of(vaccins, suivi));
            when(execution.ouvrir(any())).thenReturn(ResultatOperation.acceptee(OPERATION, List.of()));

            BudgetExecutoireOutput resultat = adapter.rendreExecutoire(saisie("  DG-2026-087 ", DATE_DECISION));

            verify(utilsService).hasPermission(Permissions.RENDRE_EXECUTOIRE_BUDGET_EXERCICE);
            assertEquals(EtatExercice.EXECUTOIRE, exercice.getEtat());
            assertEquals("DG-2026-087", exercice.getDecisionExecutoireReference());
            assertEquals(DATE_DECISION, exercice.getDecisionExecutoireDate());
            assertEquals(DOCUMENT, exercice.getDecisionExecutoireDocumentId());
            assertEquals(DG, exercice.getRenduExecutoirePar());
            assertEquals(HORLOGE.instant(), exercice.getRenduExecutoireLe());
            assertEquals(OPERATION, exercice.getOperationOuvertureId());
            verify(exerciceRepository).saveAndFlush(exercice);

            ArgumentCaptor<OperationInput> ouverture = ArgumentCaptor.forClass(OperationInput.class);
            verify(execution).ouvrir(ouverture.capture());
            assertEquals("budget-executoire-" + EXERCICE_2027, ouverture.getValue().cle());
            assertEquals(new PieceOrigine("BUDGET", "DECISION_EXECUTOIRE", "DG-2026-087"), ouverture.getValue().piece());
            assertEquals(DATE_DECISION, ouverture.getValue().dateOperation());
            assertEquals(List.of(new Imputation(vaccins.getId(), 10_000_000L), new Imputation(suivi.getId(), 2_500_000L)),
                    ouverture.getValue().imputations());

            assertEquals(2, resultat.lignesOuvertes());
            assertEquals(12_500_000L, resultat.creditOuvert());
            assertEquals("DG-2026-087", resultat.exercice().decisionExecutoire().reference());
        }

        @Test
        @DisplayName("Une ouverture refusée par le journal annule tout : 409 avec le motif du journal")
        void ouvertureRefusee() {
            connecte();
            pret(List.of(ligne(10_000_000L)));
            when(execution.ouvrir(any())).thenReturn(ResultatOperation.refusee(
                    RefusOperation.simple("BUDGET_NON_EXECUTOIRE", "Le budget 2027 n'est pas encore exécutoire.")));

            refus(ConflitMetierException.class, "BUDGET_NON_EXECUTOIRE",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
        }

        @Test
        @DisplayName("Décision concurrente : la seconde échoue sur la version de l'exercice, sans rien ouvrir")
        void decisionConcurrente() {
            connecte();
            pret(List.of(ligne(10_000_000L)));
            when(exerciceRepository.saveAndFlush(any()))
                    .thenThrow(new ObjectOptimisticLockingFailureException(ExerciceBudgetaireEntity.class, EXERCICE_2027));

            refus(ConflitMetierException.class, "EXERCICE_MODIFIE_ENTRE_TEMPS",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            verify(execution, never()).ouvrir(any());
        }

        @Test
        @DisplayName("Sans la permission : refusée avant toute lecture")
        void sansPermission() {
            doThrow(new AccesRefuseException("refus")).when(utilsService)
                    .hasPermission(Permissions.RENDRE_EXECUTOIRE_BUDGET_EXERCICE);

            assertThrows(AccesRefuseException.class, () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            verifyNoInteractions(exerciceRepository, ged, execution);
        }
    }

    @Nested
    @DisplayName("Refus, avant tout archivage")
    class Refus {

        @Test
        @DisplayName("Sans numéro ni date ni document : les champs manquants signalés")
        void champsManquants() {
            RequeteInvalideException e = refus(RequeteInvalideException.class, "DECISION_INCOMPLETE",
                    () -> adapter.rendreExecutoire(new RendreExecutoireInput(2027, " ", null, null)));
            assertEquals(List.of("reference", "dateDecision", "document"), e.getDetails().get("champsManquants"));
            verifyNoInteractions(exerciceRepository, ged, execution);
        }

        @Test
        @DisplayName("Document qui n'est pas un PDF : 400")
        void pasUnPdf() {
            refus(RequeteInvalideException.class, "DECISION_PAS_PDF", () -> adapter.rendreExecutoire(
                    new RendreExecutoireInput(2027, "DG-2026-087", DATE_DECISION, decision("<html>".getBytes()))));
            verifyNoInteractions(ged);
        }

        @Test
        @DisplayName("Exercice inconnu : 404")
        void exerciceInconnu() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.empty());

            assertThrows(RessourceIntrouvableException.class,
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
        }

        @Test
        @DisplayName("Scénario 2 et cycle : en préparation, déjà exécutoire ou clos, refusé")
        void etatsRefuses() {
            for (var cas : List.of(
                    new Object[]{EtatExercice.EN_PREPARATION, "BUDGET_PAS_APPROUVE"},
                    new Object[]{EtatExercice.EXECUTOIRE, "BUDGET_DEJA_EXECUTOIRE"},
                    new Object[]{EtatExercice.CLOS, "EXERCICE_CLOS"})) {
                when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice((EtatExercice) cas[0])));
                refus(ConflitMetierException.class, (String) cas[1],
                        () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            }
            verifyNoInteractions(ged, execution);
        }

        @Test
        @DisplayName("Date future, antérieure à la résolution du CA, ou hors de N-1..N : 400")
        void datesRefusees() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));

            refus(RequeteInvalideException.class, "DECISION_DATE_FUTURE",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", LocalDate.of(2026, 11, 24))));
            RequeteInvalideException avant = refus(RequeteInvalideException.class, "DECISION_AVANT_RESOLUTION",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", LocalDate.of(2026, 11, 14))));
            assertEquals("2026-11-15", avant.getDetails().get("dateResolution"));

            ExerciceBudgetaireEntity ancien = exercice(EtatExercice.APPROUVE_CA);
            ancien.setResolutionCaDate(LocalDate.of(2025, 1, 10));
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(ancien));
            refus(RequeteInvalideException.class, "DECISION_DATE_HORS_PERIODE",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", LocalDate.of(2025, 12, 31))));
            verifyNoInteractions(ged, execution);
        }

        @Test
        @DisplayName("Une demande en attente sur l'exercice : 409")
        void demandeEnAttente() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(
                    EXERCICE_2027.toString(), MakerCheckerEntityName.BUDGET_EXERCICE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(new MakerCheckerRequestEntity()));

            refus(ConflitMetierException.class, "EXERCICE_DEMANDE_EN_ATTENTE",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            verifyNoInteractions(ged, execution);
        }

        @Test
        @DisplayName("Ligne dont une dimension est désactivée : 409, les lignes citées")
        void dimensionsInactives() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            when(ligneRepository.dimensionsInactives(EXERCICE_2027)).thenReturn(List.<Object[]>of(
                    new Object[]{"P01-A01-T01", "RANCH_NDOKAYO", "6052", true, true, false, null},
                    new Object[]{"P01-A02-T01", "RANCH_NDOKAYO", "6053", false, true, true, false}));

            ConflitMetierException e = refus(ConflitMetierException.class, "DIMENSIONS_INACTIVES",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            assertEquals(2, e.getDetails().get("nombreLignes"));
            assertEquals(List.of("P01-A01-T01 × RANCH_NDOKAYO × 6052 : dimension désactivée : nature",
                            "P01-A02-T01 × RANCH_NDOKAYO × 6053 : dimensions désactivées : structure, source"),
                    e.getDetails().get("lignes"));
            verifyNoInteractions(ged, execution);
        }

        @Test
        @DisplayName("Aucune ligne à crédit non nul : 409, rien à ouvrir")
        void sansCredit() {
            when(exerciceRepository.findByAnnee(2027)).thenReturn(Optional.of(exercice(EtatExercice.APPROUVE_CA)));
            when(ligneRepository.dimensionsInactives(EXERCICE_2027)).thenReturn(List.of());
            when(ligneRepository.findByExerciceIdAndCreditInitialGreaterThanOrderById(EXERCICE_2027, 0L))
                    .thenReturn(List.of());

            refus(ConflitMetierException.class, "BUDGET_SANS_CREDIT",
                    () -> adapter.rendreExecutoire(saisie("DG-2026-087", DATE_DECISION)));
            verifyNoInteractions(ged, execution);
        }
    }
}
