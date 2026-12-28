package com.sodepa.erp.budgetaire.execution;

import com.sodepa.erp.budgetaire.execution.application.OperationEnregistree;
import com.sodepa.erp.budgetaire.execution.application.RegimeTransitoire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.LigneApresOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation.Statut;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.ExecutionBudgetaireAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.MouvementBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.OperationBudgetaireEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.MouvementBudgetaireRepository.SoldeLigne;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.OperationBudgetaireRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository.CompteursLigne;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Règles de US-BUD-113 pour le journal des mouvements : plan des mouvements,
 * refus, idempotence. Le verrou et la concurrence sont éprouvés sur une base
 * réelle par {@link ExecutionBudgetaireIntegrationTest}.
 */
@ExtendWith(MockitoExtension.class)
class ExecutionBudgetaireAdapterTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2027-03-15T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final String AGENT = "33333333-3333-3333-3333-333333333333";
    private static final UUID EXERCICE = UUID.randomUUID();
    private static final UUID LIGNE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID AUTRE_LIGNE = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID NATURE = UUID.randomUUID();
    private static final PieceOrigine DA = new PieceOrigine("ACHATS", "DEMANDE_ACQUISITION", "DA-2027-0042");

    @Mock private OperationBudgetaireRepository operationRepository;
    @Mock private MouvementBudgetaireRepository mouvementRepository;
    @Mock private SituationLigneRepository situationRepository;
    @Mock private LigneBudgetaireRepository ligneRepository;
    @Mock private ExerciceBudgetaireRepository exerciceRepository;
    @Mock private NatureBudgetaireRepository natureRepository;
    @Mock private RegimeTransitoire regimeTransitoire;
    @Mock private LigneBudgetaireAdapter lignes;
    @Mock private UtilsService utilsService;
    @Mock private EntityManager entityManager;
    @Mock private ApplicationEventPublisher evenements;

    private ExecutionBudgetaireAdapter adapter;
    private ExerciceBudgetaireEntity exercice;
    private SensBudgetaire sens = SensBudgetaire.DEPENSE;
    private final Map<UUID, Compteurs> situations = new HashMap<>();
    private final List<Object> persistes = new ArrayList<>();

    /** Compteurs d'une ligne tels que la base les rendrait sous verrou. */
    private record Compteurs(UUID getLigneId, Long getCreditOuvert, Long getMisDeCote, Long getEngage,
                             Long getLiquide, Long getPaye, Long getRealise) implements CompteursLigne {
        static Compteurs de(UUID ligne, long ouvert, long misDeCote, long engage) {
            return new Compteurs(ligne, ouvert, misDeCote, engage, 0L, 0L, 0L);
        }
    }

    private record Solde(UUID getLigneId, Long getSolde) implements SoldeLigne {
    }

    @BeforeEach
    void preparer() {
        adapter = new ExecutionBudgetaireAdapter(new MoteurExecution(operationRepository, mouvementRepository,
                situationRepository, ligneRepository, exerciceRepository, natureRepository, regimeTransitoire, lignes,
                utilsService, entityManager, evenements, HORLOGE), ligneRepository, situationRepository);
        lenient().when(natureRepository.findAllById(any())).thenAnswer(i -> List.of(
                NatureBudgetaireEntity.builder().id(NATURE).sens(sens).build()));
        lenient().when(regimeTransitoire.plafonds(any(), anyCollection(), any())).thenReturn(Optional.empty());
        exercice = ExerciceBudgetaireEntity.builder().id(EXERCICE).annee(2027).etat(EtatExercice.EXECUTOIRE).build();

        lenient().when(utilsService.getCurrentUserData()).thenReturn(new UserData("agent", "Agent du budget", AGENT,
                Set.of(), "agent@sodepa.cm", Set.of(), "session", "jwt", "iam", Set.of(), false));
        lenient().when(exerciceRepository.findById(EXERCICE)).thenAnswer(i -> Optional.of(exercice));
        lenient().when(ligneRepository.findAllById(anyCollection())).thenAnswer(i -> {
            List<LigneBudgetaireEntity> trouvees = new ArrayList<>();
            for (UUID id : i.<Collection<UUID>>getArgument(0)) {
                if (situations.containsKey(id)) {
                    trouvees.add(LigneBudgetaireEntity.builder().id(id).exerciceId(EXERCICE).natureId(NATURE)
                            .creditInitial(0L).build());
                }
            }
            return trouvees;
        });
        lenient().when(situationRepository.verrouiller(anyCollection())).thenAnswer(i -> i.<Collection<UUID>>getArgument(0)
                .stream().map(situations::get).toList());
        lenient().when(operationRepository.findByCleIdempotence(anyString())).thenReturn(Optional.empty());
        lenient().when(lignes.libelle(any(UUID.class))).thenReturn("Ranch de Ndokayo × P01-A01-01-T01 × 6043");
        lenient().doAnswer(i -> persistes.add(i.getArgument(0))).when(entityManager).persist(any());
    }

    private List<MouvementBudgetaireEntity> mouvementsEcrits() {
        return persistes.stream().filter(MouvementBudgetaireEntity.class::isInstance)
                .map(MouvementBudgetaireEntity.class::cast).toList();
    }

    private OperationBudgetaireEntity operationEcrite() {
        return persistes.stream().filter(OperationBudgetaireEntity.class::isInstance)
                .map(OperationBudgetaireEntity.class::cast).findFirst().orElseThrow();
    }

    private static OperationInput visa(String cle, UUID ligne, long montant) {
        return new OperationInput(cle, DA, null, List.of(new Imputation(ligne, montant)));
    }

    private static OperationBudgetaireEntity operation(String cle, TypeOperation type, String empreinte) {
        return OperationBudgetaireEntity.builder().id(UUID.randomUUID()).cleIdempotence(cle).type(type)
                .exerciceId(EXERCICE).referencePiece(cle).empreinte(empreinte).build();
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class);
        assertThat(((ApiException) e).getCode()).isEqualTo(code);
    }

    @Nested
    @DisplayName("Mise de côté")
    class MiseDeCote {

        @Test
        @DisplayName("Acceptée : mis de côté +, disponible après figé dans le mouvement, auteur = session")
        void acceptee() {
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 0L));

            ResultatOperation r = adapter.mettreDeCote(visa("DA-2027-0042", LIGNE, 2_400_000L));

            assertThat(r.statut()).isEqualTo(Statut.ACCEPTEE);
            assertThat(r.lignes()).containsExactly(new LigneApresOperation(LIGNE, 7_600_000L));
            MouvementBudgetaireEntity m = mouvementsEcrits().getFirst();
            assertThat(m.getType()).isEqualTo(TypeMouvement.MISE_DE_COTE);
            assertThat(m.getMontant()).isEqualTo(2_400_000L);
            assertThat(m.getOperationOrigineId()).as("un visa se désigne lui-même").isEqualTo(r.operationId());
            assertThat(m.getDisponibleApres()).isEqualTo(7_600_000L);
            OperationBudgetaireEntity op = operationEcrite();
            assertThat(op.getAuteur()).isEqualTo(AGENT);
            assertThat(op.getDateOperation()).as("aujourd'hui à Douala").isEqualTo(LocalDate.of(2027, 3, 15));
            assertThat(op.getReferencePiece()).isEqualTo("DA-2027-0042");
            verify(situationRepository).enregistrer(LIGNE, 10_000_000L, 2_400_000L, 0L, 0L, 0L, 0L);
        }

        @Test
        @DisplayName("Disponible insuffisant : refus CREDIT_INSUFFISANT avec le disponible, rien n'est écrit")
        void creditInsuffisant() {
            situations.put(LIGNE, Compteurs.de(LIGNE, 1_000_000L, 600_000L, 0L));

            ResultatOperation r = adapter.mettreDeCote(visa("DA-2027-0043", LIGNE, 600_000L));

            assertThat(r.statut()).isEqualTo(Statut.REFUSEE);
            assertThat(r.refus().code()).isEqualTo("CREDIT_INSUFFISANT");
            assertThat(r.refus().disponible()).isEqualTo(400_000L);
            assertThat(r.refus().montantDemande()).isEqualTo(600_000L);
            assertThat(persistes).isEmpty();
            verify(situationRepository, never()).enregistrer(any(), anyLong(), anyLong(), anyLong(), anyLong(),
                    anyLong(), anyLong());
            assertThatThrownBy(r::exigerAcceptee).isInstanceOf(ConflitMetierException.class)
                    .satisfies(e -> assertThat(((ApiException) e).getDetails())
                            .containsEntry("ligneId", LIGNE).containsEntry("disponible", 400_000L));
        }

        @Test
        @DisplayName("Budget approuvé mais pas exécutoire : refus « Le budget 2027 n'est pas encore exécutoire »")
        void budgetNonExecutoire() {
            exercice.setEtat(EtatExercice.APPROUVE_CA);
            situations.put(LIGNE, Compteurs.de(LIGNE, 0L, 0L, 0L));

            ResultatOperation r = adapter.mettreDeCote(visa("DA-2027-0044", LIGNE, 100_000L));

            assertThat(r.refus().code()).isEqualTo("BUDGET_NON_EXECUTOIRE");
            assertThat(r.refus().message()).isEqualTo("Le budget 2027 n'est pas encore exécutoire.");
        }

        @Test
        @DisplayName("Exercice clos : refus EXERCICE_CLOS")
        void exerciceClos() {
            exercice.setEtat(EtatExercice.CLOS);
            situations.put(LIGNE, Compteurs.de(LIGNE, 1_000_000L, 0L, 0L));

            assertThat(adapter.mettreDeCote(visa("DA-2027-0045", LIGNE, 100_000L)).refus().code())
                    .isEqualTo("EXERCICE_CLOS");
        }
    }

    @Nested
    @DisplayName("Idempotence")
    class Idempotence {

        @Test
        @DisplayName("Même clé, même contenu : résultat initial, rien n'est écrit ni verrouillé")
        void rejeu() {
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 0L));
            adapter.mettreDeCote(visa("DA-2027-0042", LIGNE, 2_400_000L));
            OperationBudgetaireEntity initiale = operationEcrite();
            MouvementBudgetaireEntity mouvement = mouvementsEcrits().getFirst();
            persistes.clear();
            when(operationRepository.findByCleIdempotence("DA-2027-0042")).thenReturn(Optional.of(initiale));
            when(mouvementRepository.findByOperationIdOrderByRang(initiale.getId())).thenReturn(List.of(mouvement));

            ResultatOperation r = adapter.mettreDeCote(visa("DA-2027-0042", LIGNE, 2_400_000L));

            assertThat(r.statut()).isEqualTo(Statut.REJOUEE);
            assertThat(r.operationId()).isEqualTo(initiale.getId());
            assertThat(r.lignes()).containsExactly(new LigneApresOperation(LIGNE, 7_600_000L));
            assertThat(persistes).isEmpty();
        }

        @Test
        @DisplayName("Même clé, autre contenu : 409 CLE_DEJA_UTILISEE")
        void cleReutilisee() {
            when(operationRepository.findByCleIdempotence("DA-2027-0042"))
                    .thenReturn(Optional.of(operation("DA-2027-0042", TypeOperation.MISE_DE_COTE, "autre")));

            assertThatThrownBy(() -> adapter.mettreDeCote(visa("DA-2027-0042", LIGNE, 2_500_000L)))
                    .satisfies(e -> assertCode(e, "CLE_DEJA_UTILISEE"));
        }
    }

    @Nested
    @DisplayName("Engagement, libération, désengagement")
    class Engagement {

        private final OperationBudgetaireEntity visa = operation("DA-2027-0042", TypeOperation.MISE_DE_COTE, "v");

        @BeforeEach
        void visaDe2400000() {
            lenient().when(operationRepository.findByCleIdempotence("DA-2027-0042")).thenReturn(Optional.of(visa));
            lenient().when(mouvementRepository.findByOperationIdOrderByRang(visa.getId())).thenReturn(List.of(
                    MouvementBudgetaireEntity.builder().ligneId(LIGNE).type(TypeMouvement.MISE_DE_COTE)
                            .montant(2_400_000L).operationOrigineId(visa.getId()).build()));
        }

        @Test
        @DisplayName("Le BE libère tout le reliquat du visa puis engage : mis de côté 0, engagé 2,3 M, disponible 7,7 M")
        void consommeLeVisa() {
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 2_400_000L, 0L));
            when(mouvementRepository.soldes(eq(visa.getId()), anyCollection()))
                    .thenReturn(List.of(new Solde(LIGNE, 2_400_000L)));

            ResultatOperation r = adapter.engager(new EngagementInput("BE-2027-NDK-0007",
                    new PieceOrigine("ACHATS", "BON_ENGAGEMENT", "BE-2027-NDK-0007"), null, "DA-2027-0042",
                    List.of(new Imputation(LIGNE, 2_300_000L))));

            assertThat(r.lignes()).containsExactly(new LigneApresOperation(LIGNE, 7_700_000L));
            List<MouvementBudgetaireEntity> m = mouvementsEcrits();
            assertThat(m).extracting(MouvementBudgetaireEntity::getType, MouvementBudgetaireEntity::getMontant,
                            MouvementBudgetaireEntity::getDisponibleApres)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple(TypeMouvement.LIBERATION, -2_400_000L, 10_000_000L),
                            org.assertj.core.groups.Tuple.tuple(TypeMouvement.ENGAGEMENT, 2_300_000L, 7_700_000L));
            assertThat(m.getFirst().getOperationOrigineId()).isEqualTo(visa.getId());
            assertThat(operationEcrite().getOperationOrigineId()).isEqualTo(visa.getId());
            verify(situationRepository).enregistrer(LIGNE, 10_000_000L, 0L, 2_300_000L, 0L, 0L, 0L);
        }

        @Test
        @DisplayName("Visa déjà consommé ou libéré : refus VISA_SOLDE")
        void visaSolde() {
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 2_300_000L));
            when(mouvementRepository.soldes(eq(visa.getId()), anyCollection()))
                    .thenReturn(List.of(new Solde(LIGNE, 0L)));

            assertThat(adapter.liberer(new LiberationInput("LIB-DA-2027-0042", DA, null, "DA-2027-0042"))
                    .refus().code()).isEqualTo("VISA_SOLDE");
        }

        @Test
        @DisplayName("Une clé de visa qui désigne un engagement : 400 VISA_ATTENDU")
        void visaAttendu() {
            when(operationRepository.findByCleIdempotence("BE-2027-NDK-0007"))
                    .thenReturn(Optional.of(operation("BE-2027-NDK-0007", TypeOperation.ENGAGEMENT, "e")));

            assertThatThrownBy(() -> adapter.liberer(new LiberationInput("LIB-1", DA, null, "BE-2027-NDK-0007")))
                    .satisfies(e -> assertCode(e, "VISA_ATTENDU"));
        }

        /** Soldes d'un engagement non liquidé. */
        private void engage(OperationBudgetaireEntity be, List<SoldeLigne> soldes) {
            when(mouvementRepository.soldes(eq(be.getId()), anyCollection())).thenAnswer(i ->
                    i.<Collection<TypeMouvement>>getArgument(1).contains(TypeMouvement.ENGAGEMENT)
                            ? soldes : List.of());
        }

        @Test
        @DisplayName("Désengager plus que l'engagé restant : refus DESENGAGEMENT_EXCESSIF")
        void desengagementExcessif() {
            OperationBudgetaireEntity be = operation("BE-2027-NDK-0009", TypeOperation.ENGAGEMENT, "e");
            when(operationRepository.findByCleIdempotence("BE-2027-NDK-0009")).thenReturn(Optional.of(be));
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 3_000_000L));
            engage(be, List.of(new Solde(LIGNE, 2_000_000L)));

            ResultatOperation r = adapter.desengager(new DesengagementInput("ANN-1", DA, null, "BE-2027-NDK-0009",
                    List.of(new Imputation(LIGNE, 2_500_000L))));

            assertThat(r.refus().code()).isEqualTo("DESENGAGEMENT_EXCESSIF");
            assertThat(persistes).isEmpty();
        }

        @Test
        @DisplayName("Une ligne en dépassement accepte encore un désengagement, qui lui rend du disponible")
        void desengagementSurLigneEnDepassement() {
            OperationBudgetaireEntity be = operation("BE-2027-NDK-0010", TypeOperation.ENGAGEMENT, "e");
            when(operationRepository.findByCleIdempotence("BE-2027-NDK-0010")).thenReturn(Optional.of(be));
            situations.put(LIGNE, Compteurs.de(LIGNE, 1_000_000L, 0L, 1_500_000L));
            engage(be, List.of(new Solde(LIGNE, 1_500_000L)));

            ResultatOperation r = adapter.desengager(new DesengagementInput("ANN-2", DA, null, "BE-2027-NDK-0010",
                    List.of(new Imputation(LIGNE, 200_000L))));

            assertThat(r.statut()).isEqualTo(Statut.ACCEPTEE);
            assertThat(r.lignes()).containsExactly(new LigneApresOperation(LIGNE, -300_000L));
        }
    }

    @Nested
    @DisplayName("Correction")
    class Correction {

        @Test
        @DisplayName("Une opération déjà corrigée ne l'est pas une seconde fois")
        void dejaCorrigee() {
            OperationBudgetaireEntity visa = operation("DA-2027-0042", TypeOperation.MISE_DE_COTE, "v");
            when(operationRepository.findByCleIdempotence("DA-2027-0042")).thenReturn(Optional.of(visa));
            when(mouvementRepository.findByOperationIdOrderByRang(visa.getId())).thenReturn(List.of(
                    MouvementBudgetaireEntity.builder().ligneId(LIGNE).type(TypeMouvement.MISE_DE_COTE)
                            .montant(2_400_000L).operationOrigineId(visa.getId()).build()));
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 0L));
            when(operationRepository.existsByTypeAndOperationOrigineId(TypeOperation.CORRECTION, visa.getId()))
                    .thenReturn(true);

            assertThat(adapter.corriger(new CorrectionInput("CORR-2", DA, null, "DA-2027-0042", "Erreur"))
                    .refus().code()).isEqualTo("OPERATION_DEJA_CORRIGEE");
        }

        @Test
        @DisplayName("Un visa déjà consommé ne se corrige pas : CORRECTION_IMPOSSIBLE")
        void visaConsomme() {
            OperationBudgetaireEntity visa = operation("DA-2027-0042", TypeOperation.MISE_DE_COTE, "v");
            when(operationRepository.findByCleIdempotence("DA-2027-0042")).thenReturn(Optional.of(visa));
            when(mouvementRepository.findByOperationIdOrderByRang(visa.getId())).thenReturn(List.of(
                    MouvementBudgetaireEntity.builder().ligneId(LIGNE).type(TypeMouvement.MISE_DE_COTE)
                            .montant(2_400_000L).operationOrigineId(visa.getId()).build()));
            situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 2_300_000L));
            when(mouvementRepository.soldes(eq(visa.getId()), anyCollection())).thenAnswer(i ->
                    i.<Collection<TypeMouvement>>getArgument(1).contains(TypeMouvement.MISE_DE_COTE)
                            ? List.of(new Solde(LIGNE, 0L)) : List.of());

            assertThat(adapter.corriger(new CorrectionInput("CORR-1", DA, null, "DA-2027-0042", "Erreur"))
                    .refus().code()).isEqualTo("CORRECTION_IMPOSSIBLE");
        }

        @Test
        @DisplayName("Le motif d'une correction est obligatoire")
        void motifObligatoire() {
            assertThatThrownBy(() -> adapter.corriger(new CorrectionInput("CORR-3", DA, null, "DA-2027-0042", " ")))
                    .satisfies(e -> assertCode(e, "MOTIF_OBLIGATOIRE"));
        }
    }

    @Nested
    @DisplayName("Erreurs de l'appelant")
    class ErreursAppelant {

        @Test
        @DisplayName("Clé, pièce, imputations et montants sont contrôlés avant toute lecture")
        void controleDeLaDemande() {
            assertThatThrownBy(() -> adapter.mettreDeCote(visa(" ", LIGNE, 1L)))
                    .isInstanceOf(RequeteInvalideException.class).satisfies(e -> assertCode(e, "CLE_OBLIGATOIRE"));
            assertThatThrownBy(() -> adapter.mettreDeCote(new OperationInput("K", null, null,
                    List.of(new Imputation(LIGNE, 1L))))).satisfies(e -> assertCode(e, "PIECE_OBLIGATOIRE"));
            assertThatThrownBy(() -> adapter.mettreDeCote(new OperationInput("K", DA, null, List.of())))
                    .satisfies(e -> assertCode(e, "IMPUTATION_OBLIGATOIRE"));
            assertThatThrownBy(() -> adapter.mettreDeCote(visa("K", LIGNE, 0L)))
                    .satisfies(e -> assertCode(e, "MONTANT_INVALIDE"));
            assertThatThrownBy(() -> adapter.mettreDeCote(visa("K", LIGNE, -5L)))
                    .satisfies(e -> assertCode(e, "MONTANT_INVALIDE"));
            assertThatThrownBy(() -> adapter.mettreDeCote(new OperationInput("K", DA, null,
                    List.of(new Imputation(LIGNE, 1L), new Imputation(LIGNE, 2L)))))
                    .satisfies(e -> assertCode(e, "LIGNE_EN_DOUBLE"));
            verify(operationRepository, never()).findByCleIdempotence(anyString());
        }

        @Test
        @DisplayName("Ligne inconnue : 400 LIGNE_INTROUVABLE")
        void ligneInconnue() {
            assertThatThrownBy(() -> adapter.mettreDeCote(visa("K", AUTRE_LIGNE, 1L)))
                    .satisfies(e -> assertCode(e, "LIGNE_INTROUVABLE"));
        }
    }

    @Test
    @DisplayName("Une dépense ne s'impute pas sur une ligne de recette : refus SENS_DE_LIGNE_INCOMPATIBLE")
    void mauvaisSens() {
        sens = SensBudgetaire.RECETTE;
        situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 0L));

        ResultatOperation r = adapter.mettreDeCote(visa("DA-2027-0060", LIGNE, 100_000L));

        assertThat(r.refus().code()).isEqualTo("SENS_DE_LIGNE_INCOMPATIBLE");
        assertThat(r.refus().message()).contains("est une ligne de recette : une dépense ne s'y impute pas");
        assertThat(persistes).isEmpty();
    }

    @Test
    @DisplayName("La paie passe en dépassement ; le même engagement sans dérogation est refusé en disant ce qui manque")
    void depassementDeLaPaie() {
        situations.put(LIGNE, Compteurs.de(LIGNE, 2_000_000L, 0L, 0L));
        List<Imputation> salaires = List.of(new Imputation(LIGNE, 6_500_000L));

        ResultatOperation refus = adapter.engager(new EngagementInput("PAIE-1", DA, null, null, salaires));
        ResultatOperation paie = adapter.engager(new EngagementInput("PAIE-2", DA, null, null, salaires, true));

        assertThat(refus.refus().message().replaceAll("[\\s\\u00a0\\u202f]", "")).contains("ilmanque4500000FCFA");
        assertThat(paie.lignes()).containsExactly(new LigneApresOperation(LIGNE, -4_500_000L));
    }

    @Test
    @DisplayName("Une opération enregistrée est annoncée une fois ; un refus et un rejeu n'annoncent rien")
    void annonce() {
        situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 7_900_000L));

        ResultatOperation r = adapter.engager(new EngagementInput("BE-2027-NDK-0012", DA, null, null,
                List.of(new Imputation(LIGNE, 200_000L))));
        adapter.engager(new EngagementInput("BE-2027-NDK-0013", DA, null, null,
                List.of(new Imputation(LIGNE, 20_000_000L))));

        verify(evenements, times(1)).publishEvent(any(OperationEnregistree.class));
        verify(evenements).publishEvent(new OperationEnregistree(r.operationId(), TypeOperation.ENGAGEMENT, EXERCICE,
                List.of(new OperationEnregistree.Ligne(LIGNE, 10_000_000L, 7_900_000L, 8_100_000L, 1_900_000L))));
    }

    @Test
    @DisplayName("BE sur deux lignes : les lignes sont verrouillées ensemble, et l'opération porte un mouvement par ligne")
    void engagementMultiLigne() {
        situations.put(LIGNE, Compteurs.de(LIGNE, 10_000_000L, 0L, 0L));
        situations.put(AUTRE_LIGNE, Compteurs.de(AUTRE_LIGNE, 2_500_000L, 0L, 0L));

        ResultatOperation r = adapter.engager(new EngagementInput("BE-2027-NDK-0011", DA, null, null,
                List.of(new Imputation(AUTRE_LIGNE, 500_000L), new Imputation(LIGNE, 1_000_000L))));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<UUID>> verrou = ArgumentCaptor.forClass(Collection.class);
        verify(situationRepository).verrouiller(verrou.capture());
        assertThat(verrou.getValue()).containsExactly(LIGNE, AUTRE_LIGNE);
        assertThat(r.lignes()).containsExactly(new LigneApresOperation(LIGNE, 9_000_000L),
                new LigneApresOperation(AUTRE_LIGNE, 2_000_000L));
        assertThat(mouvementsEcrits()).extracting(MouvementBudgetaireEntity::getRang).containsExactly(0, 1);
    }
}
