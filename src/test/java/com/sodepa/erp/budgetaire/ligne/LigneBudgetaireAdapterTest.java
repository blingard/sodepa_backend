package com.sodepa.erp.budgetaire.ligne;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.perimetre.Perimetre;
import com.sodepa.erp.budgetaire.commun.perimetre.PerimetreBudgetaire;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.SituationLigneEntity;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.exercice.infrastructure.repo.ExerciceBudgetaireRepository;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.ligne.application.inputs.CreerLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ListerLignesInput;
import com.sodepa.erp.budgetaire.ligne.application.inputs.ModifierLigneInput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.LigneBudgetaireOutput;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.BrancheNomenclature;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.UsageReferentielsLignes;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.regles.RegleCreationLigne;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.event.DemandeLigneEvent;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.NatureBudgetaireEntity;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SectionBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.entities.SensBudgetaire;
import com.sodepa.erp.budgetaire.nature.infrastructure.repo.NatureBudgetaireRepository;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.repo.ElementProgrammatiqueRepository;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.structure.infrastructure.repo.StructureBudgetaireRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.repo.CompteRepository;
import com.sodepa.erp.organigramme.infrastructure.entities.UniteOrganisationnelleEntity;
import com.sodepa.erp.organigramme.infrastructure.repo.UniteOrganisationnelleRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.Constat;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.VerificationCreation;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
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

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Règles de US-BUD-109 pour les lignes budgétaires. */
@ExtendWith(MockitoExtension.class)
class LigneBudgetaireAdapterTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-30T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    private static final UUID EXERCICE = UUID.randomUUID();
    private static final UUID UNITE = UUID.randomUUID();
    private static final UUID STRUCTURE = UUID.randomUUID();
    private static final UUID PROGRAMME = UUID.randomUUID();
    private static final UUID ACTION = UUID.randomUUID();
    private static final UUID ACTIVITE = UUID.randomUUID();
    private static final UUID TACHE = UUID.randomUUID();
    private static final UUID PRODUITS_VETO = UUID.randomUUID();
    private static final UUID VENTES_BOVINS = UUID.randomUUID();
    private static final UUID RESSOURCES_PROPRES = UUID.randomUUID();
    private static final long DIX_MILLIONS = 10_000_000L;

    @Mock private LigneBudgetaireRepository ligneRepository;
    @Mock private ExerciceBudgetaireRepository exerciceRepository;
    @Mock private StructureBudgetaireRepository structureRepository;
    @Mock private UniteOrganisationnelleRepository uniteRepository;
    @Mock private ElementProgrammatiqueRepository elementRepository;
    @Mock private NatureBudgetaireRepository natureRepository;
    @Mock private CompteRepository compteRepository;
    @Mock private SourceFinancementRepository sourceRepository;
    @Mock private SituationLigneRepository situationRepository;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private UserRepository utilisateurRepository;
    @Mock private WorkflowOperationEnAttenteRepository saisies;
    @Mock private PerimetreBudgetaire perimetre;

    private LigneBudgetaireAdapter adapter;
    private ExerciceBudgetaireEntity exercice;
    private final Map<UUID, ElementProgrammatiqueEntity> elements = new HashMap<>();

    @BeforeEach
    void preparer() {
        BrancheNomenclature branche = new BrancheNomenclature(elementRepository);
        adapter = new LigneBudgetaireAdapter(ligneRepository, exerciceRepository, structureRepository, uniteRepository,
                elementRepository, natureRepository, compteRepository, sourceRepository, situationRepository, branche,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE),
                utilsService, HORLOGE, new ControleCreation(demandeRepository, saisies),
                new RegleCreationLigne(() -> adapter, ligneRepository), perimetre, null);
        lenient().when(perimetre.courant()).thenReturn(Perimetre.GLOBAL);

        exercice = ExerciceBudgetaireEntity.builder().id(EXERCICE).annee(2027).etat(EtatExercice.EN_PREPARATION)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31)).version(0L).build();
        lenient().when(exerciceRepository.findById(EXERCICE)).thenReturn(Optional.of(exercice));
        lenient().when(exerciceRepository.findAllById(any())).thenAnswer(i -> List.of(exercice));

        StructureBudgetaireEntity structure = StructureBudgetaireEntity.builder().id(STRUCTURE).uniteId(UNITE)
                .actif(true).build();
        UniteOrganisationnelleEntity unite = new UniteOrganisationnelleEntity();
        unite.setId(UNITE);
        unite.setCode("RANCH_NDOKAYO");
        unite.setIntitule("Ranch de Ndokayo");
        lenient().when(structureRepository.findById(STRUCTURE)).thenReturn(Optional.of(structure));
        lenient().when(structureRepository.findAllById(any())).thenReturn(List.of(structure));
        lenient().when(uniteRepository.findById(UNITE)).thenReturn(Optional.of(unite));
        lenient().when(uniteRepository.findAllById(any())).thenReturn(List.of(unite));

        element(PROGRAMME, "P01", NiveauProgrammatique.PROGRAMME, null);
        element(ACTION, "P01-A01", NiveauProgrammatique.ACTION, PROGRAMME);
        element(ACTIVITE, "P01-A01-01", NiveauProgrammatique.ACTIVITE, ACTION);
        element(TACHE, "P01-A01-01-T01", NiveauProgrammatique.TACHE, ACTIVITE);
        lenient().when(elementRepository.findById(any())).thenAnswer(i -> Optional.ofNullable(elements.get(i.<UUID>getArgument(0))));
        lenient().when(elementRepository.findAllById(any())).thenAnswer(i -> List.copyOf(elements.values()));
        lenient().when(elementRepository.findByParentIdIn(anyCollection())).thenReturn(List.of());

        NatureBudgetaireEntity veto = NatureBudgetaireEntity.builder().id(PRODUITS_VETO).code("6043")
                .libelle("Produits vétérinaires").section(SectionBudgetaire.FONCTIONNEMENT).sens(SensBudgetaire.DEPENSE)
                .compteId(UUID.randomUUID()).actif(true).build();
        NatureBudgetaireEntity ventes = NatureBudgetaireEntity.builder().id(VENTES_BOVINS).code("7011")
                .libelle("Ventes de bovins").section(SectionBudgetaire.PRODUITS).sens(SensBudgetaire.RECETTE)
                .compteId(UUID.randomUUID()).actif(true).build();
        lenient().when(natureRepository.findById(PRODUITS_VETO)).thenReturn(Optional.of(veto));
        lenient().when(natureRepository.findById(VENTES_BOVINS)).thenReturn(Optional.of(ventes));
        lenient().when(natureRepository.findAllById(any())).thenReturn(List.of(veto, ventes));

        SourceFinancementEntity rp = SourceFinancementEntity.builder().id(RESSOURCES_PROPRES).code("RP")
                .libelle("Ressources propres").type(TypeSourceFinancement.RESSOURCES_PROPRES).actif(true).build();
        lenient().when(sourceRepository.findById(RESSOURCES_PROPRES)).thenReturn(Optional.of(rp));
        lenient().when(sourceRepository.findAllById(any())).thenReturn(List.of(rp));

        lenient().when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any()))
                .thenReturn(List.of());
    }

    private void element(UUID id, String code, NiveauProgrammatique niveau, UUID parentId) {
        elements.put(id, ElementProgrammatiqueEntity.builder().id(id).code(code).libelle("Élément " + code)
                .niveau(niveau).parentId(parentId).actif(true).build());
    }

    private static CreerLigneInput ndokayoVeto(Long credit) {
        return new CreerLigneInput(EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO, RESSOURCES_PROPRES, credit);
    }

    private static UUID idNdokayoVeto() {
        return LigneBudgetaireAdapter.identifiantPour(EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO);
    }

    private static LigneBudgetaireEntity ligneNdokayoVeto() {
        return LigneBudgetaireEntity.builder().id(idNdokayoVeto()).exerciceId(EXERCICE).structureId(STRUCTURE)
                .elementId(TACHE).natureId(PRODUITS_VETO).sourceId(RESSOURCES_PROPRES).creditInitial(DIX_MILLIONS)
                .creePar(CHEF_BUDGET).creeLe(HORLOGE.instant()).validePar(VALIDATEUR).valideLe(HORLOGE.instant())
                .version(0L).build();
    }

    private void connecte(String userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private MakerCheckerRequestEntity demandeEnAttente(UUID ligneId, DemandeLigneEvent charge) {
        MakerCheckerRequestEntity demande = MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BUDGET_LIGNE)
                .entityPk(ligneId.toString()).makerId(CHEF_BUDGET).status(MakerCheckerStatus.PENDING)
                .payload(charge.versCharge()).checkerOperationType(charge.operation().typeMakerChecker())
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS)).build();
        when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
        return demande;
    }

    private void valider(MakerCheckerRequestEntity demande) {
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    /** Création refusée : code et champ du premier refus, sans demande soumise. */
    private void refus(CreerLigneInput input, String code, String champ) {
        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> adapter.initCreer(input));
        assertCode(code, e);
        assertEquals(champ, e.getVerification().constats().stream().filter(Constat::bloquant)
                .findFirst().orElseThrow().champ());
        verifyNoInteractions(workflowService);
    }

    private static String cleNdokayoVeto() {
        return EXERCICE + "|" + STRUCTURE + "|" + TACHE + "|" + PRODUITS_VETO;
    }

    @Nested
    @DisplayName("Création")
    class Creation {

        @Test
        @DisplayName("Scénario 1 : la ligne Ndokayo × T01 × produits vétérinaires part au maker-checker")
        void soumetLaLigne() {
            UUID demandeId = UUID.randomUUID();
            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(demandeId);

            SubmissionOutput accuse = adapter.initCreer(ndokayoVeto(DIX_MILLIONS));

            assertEquals(new SubmissionOutput(demandeId, idNdokayoVeto()), accuse);
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_LIGNE);
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_LIGNE, idNdokayoVeto().toString(),
                    Map.of("operation", "CREER", "exerciceId", EXERCICE.toString(), "structureId", STRUCTURE.toString(),
                            "elementId", TACHE.toString(), "natureId", PRODUITS_VETO.toString(),
                            "sourceId", RESSOURCES_PROPRES.toString(), "creditInitial", DIX_MILLIONS),
                    MakerCheckerOperationType.CREATE, null,
                    new com.sodepa.erp.share.doublons.SignalementDoublon(cleNdokayoVeto(), null, List.of()));
        }

        @Test
        @DisplayName("Après validation, la ligne existe dans l'exercice 2027 en préparation")
        void validationCreeLaLigne() {
            MakerCheckerRequestEntity demande = demandeEnAttente(idNdokayoVeto(), DemandeLigneEvent.creation(
                    EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO, RESSOURCES_PROPRES, DIX_MILLIONS));

            valider(demande);

            ArgumentCaptor<LigneBudgetaireEntity> ecrite = ArgumentCaptor.forClass(LigneBudgetaireEntity.class);
            verify(ligneRepository).saveAndFlush(ecrite.capture());
            assertEquals(idNdokayoVeto(), ecrite.getValue().getId());
            assertEquals(EXERCICE, ecrite.getValue().getExerciceId());
            assertEquals(DIX_MILLIONS, ecrite.getValue().getCreditInitial());
            assertEquals(CHEF_BUDGET, ecrite.getValue().getCreePar());
            assertEquals(VALIDATEUR, ecrite.getValue().getValidePar());
            verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
        }

        @Test
        @DisplayName("Scénario 2 : une seconde ligne de même combinaison en 2027 est refusée")
        void refuseLeDoublon() {
            when(ligneRepository.memeCombinaison(cleNdokayoVeto())).thenReturn(List.<Object[]>of(
                    new Object[]{idNdokayoVeto().toString(), "P01-A01-01-T01 × 6043"}));

            CreationContesteeException e = assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(ndokayoVeto(5_000_000L)));

            assertCode(Constat.DOUBLON_CERTAIN, e);
            assertEquals(409, e.getStatus().value());
            assertEquals("Combinaison exercice, structure, élément et nature identique à une fiche existante :"
                    + " la création est impossible.", e.getMessage());
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("Références inconnues : chacune refusée sous son champ")
        void refuseLesReferencesInconnues() {
            VerificationCreation verification = adapter.verifierCreation(new CreerLigneInput(UUID.randomUUID(),
                    UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), DIX_MILLIONS));

            assertEquals(List.of("exerciceId", "structureId", "elementId", "natureId", "sourceId"),
                    verification.constats().stream().map(Constat::champ).toList());
        }

        @Test
        @DisplayName("La vérification rend le doublon sans rien écrire")
        void verifierCreationNEcritRien() {
            when(ligneRepository.memeCombinaison(cleNdokayoVeto())).thenReturn(List.<Object[]>of(
                    new Object[]{idNdokayoVeto().toString(), "P01-A01-01-T01 × 6043"}));

            VerificationCreation verification = adapter.verifierCreation(ndokayoVeto(DIX_MILLIONS));

            assertEquals(List.of(Constat.DOUBLON_CERTAIN),
                    verification.constats().stream().map(Constat::code).toList());
            verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_LIGNE);
            verifyNoInteractions(workflowService);
            verify(ligneRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Une seconde demande sur la même combinaison attend : refusée")
        void refuseUneSecondeDemande() {
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(idNdokayoVeto().toString(),
                    MakerCheckerEntityName.BUDGET_LIGNE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder().id(UUID.randomUUID()).build()));

            ConflitMetierException e = assertThrows(ConflitMetierException.class,
                    () -> adapter.initCreer(ndokayoVeto(DIX_MILLIONS)));

            assertCode("LIGNE_DEMANDE_EN_ATTENTE", e);
        }

        @Test
        @DisplayName("Un élément qui se détaille en éléments plus fins ne reçoit pas de ligne")
        void refuseUnElementNonTerminal() {
            when(elementRepository.existsByParentIdAndActifTrue(ACTIVITE)).thenReturn(true);

            refus(new CreerLigneInput(EXERCICE, STRUCTURE, ACTIVITE, PRODUITS_VETO, RESSOURCES_PROPRES, DIX_MILLIONS),
                    "ELEMENT_NON_TERMINAL", "elementId");
        }

        @Test
        @DisplayName("Un élément qu'un plan de codification retire pendant l'exercice ne reçoit pas de ligne ; "
                + "retiré après, si")
        void refuseUnElementRetire() {
            elements.get(TACHE).setRetraitPrevuLe(LocalDate.of(2027, 7, 1));

            refus(ndokayoVeto(DIX_MILLIONS), "ELEMENT_RETIRE", "elementId");

            elements.get(TACHE).setRetraitPrevuLe(LocalDate.of(2028, 1, 1));
            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any()))
                    .thenReturn(UUID.randomUUID());
            adapter.initCreer(ndokayoVeto(DIX_MILLIONS));
        }

        @Test
        @DisplayName("Une tâche dont l'action porte déjà une ligne de la structure est refusée")
        void refuseUneBrancheDejaBudgetee() {
            when(ligneRepository.existsByExerciceIdAndStructureIdAndElementIdIn(EXERCICE, STRUCTURE,
                    Set.of(ACTIVITE, ACTION, PROGRAMME))).thenReturn(true);

            refus(ndokayoVeto(DIX_MILLIONS), "BRANCHE_DEJA_BUDGETEE", "elementId");
        }

        @Test
        @DisplayName("Une dépense sans source est refusée ; une recette s'en passe")
        void sourceObligatoirePourUneDepense() {
            refus(new CreerLigneInput(EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO, null, DIX_MILLIONS),
                    "SOURCE_OBLIGATOIRE", "sourceId");

            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any()))
                    .thenReturn(UUID.randomUUID());
            adapter.initCreer(new CreerLigneInput(EXERCICE, STRUCTURE, TACHE, VENTES_BOVINS, null, 45_000_000L));
            verify(workflowService).submitChange(eq(MakerCheckerEntityName.BUDGET_LIGNE), anyString(), any(),
                    eq(MakerCheckerOperationType.CREATE), any(), any());
        }

        @Test
        @DisplayName("Un crédit négatif ou absent est refusé ; un crédit nul est accepté")
        void controleLeCredit() {
            refus(ndokayoVeto(-1L), "CREDIT_INVALIDE", "creditInitial");
            refus(ndokayoVeto(null), "CREDIT_OBLIGATOIRE", "creditInitial");

            when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any()))
                    .thenReturn(UUID.randomUUID());
            adapter.initCreer(ndokayoVeto(0L));
        }

        @Test
        @DisplayName("Un exercice approuvé par le CA ne reçoit plus de ligne")
        void refuseUnExerciceApprouve() {
            exercice.setEtat(EtatExercice.APPROUVE_CA);

            refus(ndokayoVeto(DIX_MILLIONS), "BUDGET_VERROUILLE", "exerciceId");
        }

        @Test
        @DisplayName("Approbation du CA en attente (US-BUD-102) : le budget est figé, à la demande comme à la décision")
        void refuseUnBudgetEnApprobation() {
            MakerCheckerRequestEntity creation = demandeEnAttente(idNdokayoVeto(), DemandeLigneEvent.creation(
                    EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO, RESSOURCES_PROPRES, DIX_MILLIONS));
            when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(EXERCICE.toString(),
                    MakerCheckerEntityName.BUDGET_EXERCICE, MakerCheckerStatus.PENDING))
                    .thenReturn(List.of(MakerCheckerRequestEntity.builder().id(UUID.randomUUID())
                            .entityName(MakerCheckerEntityName.BUDGET_EXERCICE).entityPk(EXERCICE.toString())
                            .status(MakerCheckerStatus.PENDING).makerId(CHEF_BUDGET)
                            .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS)).build()));

            assertCode("BUDGET_EN_APPROBATION", assertThrows(CreationContesteeException.class,
                    () -> adapter.initCreer(ndokayoVeto(DIX_MILLIONS))));
            assertCode("BUDGET_EN_APPROBATION", assertThrows(CreationContesteeException.class, () -> valider(creation)));
            verify(ligneRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("Les règles sont rejouées : un exercice approuvé entre la demande et la décision bloque la création")
        void rejoueLesReglesALaValidation() {
            MakerCheckerRequestEntity demande = demandeEnAttente(idNdokayoVeto(), DemandeLigneEvent.creation(
                    EXERCICE, STRUCTURE, TACHE, PRODUITS_VETO, RESSOURCES_PROPRES, DIX_MILLIONS));
            exercice.setEtat(EtatExercice.APPROUVE_CA);

            assertThrows(CreationContesteeException.class, () -> valider(demande));

            verify(ligneRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("Lecture")
    class Lecture {

        @Test
        @DisplayName("Scénario 3 : une ligne exécutoire montre ses sept montants, lus dans sa situation (US-BUD-113)")
        void montreLesMontants() {
            exercice.setEtat(EtatExercice.EXECUTOIRE);
            when(ligneRepository.findById(idNdokayoVeto())).thenReturn(Optional.of(ligneNdokayoVeto()));
            when(situationRepository.findAllById(any())).thenReturn(List.of(SituationLigneEntity.builder()
                    .ligneId(idNdokayoVeto()).creditOuvert(DIX_MILLIONS).misDeCote(400_000L).engage(2_300_000L)
                    .liquide(1_000_000L).paye(500_000L).realise(0L).build()));

            LigneBudgetaireOutput fiche = adapter.consulter(idNdokayoVeto());

            verify(utilsService).hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
            assertEquals(DIX_MILLIONS, fiche.creditInitial());
            assertEquals(DIX_MILLIONS, fiche.creditOuvert());
            assertEquals(400_000L, fiche.misDeCote());
            assertEquals(2_300_000L, fiche.engage());
            assertEquals(1_000_000L, fiche.liquide());
            assertEquals(500_000L, fiche.paye());
            assertEquals(7_300_000L, fiche.disponible());
            assertFalse(fiche.modifiable());
            assertEquals("Ranch de Ndokayo", fiche.structureIntitule());
            assertEquals("P01-A01-01-T01", fiche.elementCode());
            assertEquals("6043", fiche.natureCode());
            assertEquals("RP", fiche.sourceCode());
        }

        @Test
        @DisplayName("RG-BUD-024 : le liquidé et le payé ne se retranchent pas une seconde fois")
        void formuleDuDisponible() {
            SituationLigne s = SituationLigne.de(DIX_MILLIONS, DIX_MILLIONS, 400_000L, 2_300_000L, 1_000_000L, 500_000L);

            assertEquals(7_300_000L, s.disponible());
        }

        @Test
        @DisplayName("Les totaux portent le sens et suivent l'ordre des sections, dépense avant recette")
        void totaliseParSectionEtSens() {
            when(ligneRepository.totauxParSection(eq(EXERCICE), isNull(), isNull(), isNull(), isNull(), isNull(), eq(true), any())).thenReturn(List.of(
                    new Object[]{SectionBudgetaire.PRODUITS, SensBudgetaire.RECETTE, 1L, 45_000_000L},
                    new Object[]{SectionBudgetaire.INVESTISSEMENT, SensBudgetaire.RECETTE, 1L, 30_000_000L},
                    new Object[]{SectionBudgetaire.FONCTIONNEMENT, SensBudgetaire.DEPENSE, 2L, 22_000_000L},
                    new Object[]{SectionBudgetaire.INVESTISSEMENT, SensBudgetaire.DEPENSE, 1L, 60_000_000L}));

            List<TotalSectionOutput> totaux = adapter.totaliser(
                    new ListerLignesInput(null, EXERCICE, null, null, null, null, null));

            assertEquals(List.of(
                    new TotalSectionOutput(SectionBudgetaire.FONCTIONNEMENT, SensBudgetaire.DEPENSE, 2L, 22_000_000L),
                    new TotalSectionOutput(SectionBudgetaire.INVESTISSEMENT, SensBudgetaire.DEPENSE, 1L, 60_000_000L),
                    new TotalSectionOutput(SectionBudgetaire.INVESTISSEMENT, SensBudgetaire.RECETTE, 1L, 30_000_000L),
                    new TotalSectionOutput(SectionBudgetaire.PRODUITS, SensBudgetaire.RECETTE, 1L, 45_000_000L)),
                    totaux);
            verify(utilsService).hasPermission(Permissions.GET_BUDGET_LIGNE_INFO);
        }

        @Test
        @DisplayName("Sans mouvement d'ouverture, aucun crédit n'est ouvert, même exécutoire")
        void rienNEstOuvertSansMouvement() {
            exercice.setEtat(EtatExercice.EXECUTOIRE);
            when(ligneRepository.findById(idNdokayoVeto())).thenReturn(Optional.of(ligneNdokayoVeto()));

            LigneBudgetaireOutput fiche = adapter.consulter(idNdokayoVeto());

            assertEquals(DIX_MILLIONS, fiche.creditInitial());
            assertEquals(0L, fiche.creditOuvert());
            assertEquals(0L, fiche.disponible());
        }
    }

    @Nested
    @DisplayName("Modification et suppression")
    class Modification {

        @BeforeEach
        void ligneExistante() {
            lenient().when(ligneRepository.findById(idNdokayoVeto())).thenReturn(Optional.of(ligneNdokayoVeto()));
        }

        @Test
        @DisplayName("Scénario 4 : le crédit d'un exercice exécutoire ne se modifie pas directement")
        void refuseUnCreditExecutoire() {
            exercice.setEtat(EtatExercice.EXECUTOIRE);

            ConflitMetierException e = assertThrows(ConflitMetierException.class, () -> adapter.initModifier(
                    new ModifierLigneInput(idNdokayoVeto(), RESSOURCES_PROPRES, 12_000_000L)));

            assertCode("BUDGET_VERROUILLE", e);
            assertEquals("Le budget 2027 est exécutoire : seule une réallocation modifie un crédit exécutoire.",
                    e.getMessage());
            verifyNoInteractions(workflowService);
        }

        @Test
        @DisplayName("En préparation, le nouveau crédit part au maker-checker puis s'applique")
        void modifieLeCredit() {
            when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(UUID.randomUUID());

            adapter.initModifier(new ModifierLigneInput(idNdokayoVeto(), RESSOURCES_PROPRES, 12_000_000L));

            verify(utilsService).hasPermission(Permissions.INIT_UPDATE_BUDGET_LIGNE);
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_LIGNE, idNdokayoVeto().toString(),
                    Map.of("operation", "MODIFIER", "sourceId", RESSOURCES_PROPRES.toString(),
                            "creditInitial", 12_000_000L,
                            "avant", Map.of("sourceId", RESSOURCES_PROPRES.toString(), "creditInitial", DIX_MILLIONS)),
                    MakerCheckerOperationType.UPDATE);

            valider(demandeEnAttente(idNdokayoVeto(),
                    DemandeLigneEvent.modification(RESSOURCES_PROPRES, 12_000_000L)));
            ArgumentCaptor<LigneBudgetaireEntity> ecrite = ArgumentCaptor.forClass(LigneBudgetaireEntity.class);
            verify(ligneRepository).saveAndFlush(ecrite.capture());
            assertEquals(12_000_000L, ecrite.getValue().getCreditInitial());
            assertEquals(CHEF_BUDGET, ecrite.getValue().getModifiePar());
        }

        @Test
        @DisplayName("Une demande qui ne change rien est refusée")
        void refuseUneModificationVide() {
            RequeteInvalideException e = assertThrows(RequeteInvalideException.class, () -> adapter.initModifier(
                    new ModifierLigneInput(idNdokayoVeto(), RESSOURCES_PROPRES, DIX_MILLIONS)));

            assertCode("AUCUNE_MODIFICATION", e);
        }

        @Test
        @DisplayName("Une suppression validée retire la ligne ; le valideur ne voit que la fiche en vigueur")
        void supprimeLaLigne() {
            when(workflowService.submitChange(any(), anyString(), any(), any())).thenReturn(UUID.randomUUID());
            adapter.initSupprimer(new ChangerEtatInput(idNdokayoVeto(), "Doublon de saisie"));
            verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_LIGNE, idNdokayoVeto().toString(),
                    Map.of("operation", "SUPPRIMER", "motif", "Doublon de saisie",
                            "avant", Map.of("sourceId", RESSOURCES_PROPRES.toString(), "creditInitial", DIX_MILLIONS)),
                    MakerCheckerOperationType.DELETE);

            valider(demandeEnAttente(idNdokayoVeto(), DemandeLigneEvent.suppression("Doublon de saisie")));

            verify(ligneRepository).delete(any(LigneBudgetaireEntity.class));
        }
    }

    @Test
    @DisplayName("La charge relue du JSON accepte un crédit rendu en Integer")
    void relitLaCharge() {
        Map<String, Object> charge = new HashMap<>(DemandeLigneEvent.modification(null, 1_500_000L).versCharge());
        charge.put("creditInitial", 1_500_000);

        DemandeLigneEvent relue = DemandeLigneEvent.depuisCharge(charge);

        assertEquals(OperationReferentiel.MODIFIER, relue.operation());
        assertEquals(1_500_000L, relue.creditInitial());
        assertNull(relue.sourceId());
    }

    @Test
    @DisplayName("Usage : une ligne approuvée ou exécutoire sur une tâche bloque la désactivation de son action")
    void usageRemonteLaBranche() {
        UsageReferentielsLignes usage = new UsageReferentielsLignes(ligneRepository, new BrancheNomenclature(elementRepository));
        when(elementRepository.findByParentIdIn(Set.of(ACTION))).thenReturn(List.of(elements.get(ACTIVITE)));
        when(elementRepository.findByParentIdIn(Set.of(ACTIVITE))).thenReturn(List.of(elements.get(TACHE)));
        when(ligneRepository.elementsCites(Set.of(ACTION, ACTIVITE, TACHE), List.of(EtatExercice.APPROUVE_CA, EtatExercice.EXECUTOIRE)))
                .thenReturn(true);

        assertTrue(usage.elementUtilise(ACTION));
    }
}
