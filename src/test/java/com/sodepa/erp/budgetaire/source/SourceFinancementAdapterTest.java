package com.sodepa.erp.budgetaire.source;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.CircuitReferentielBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.commun.UsageReferentiels;
import com.sodepa.erp.budgetaire.source.application.inputs.CreerSourceInput;
import com.sodepa.erp.budgetaire.source.application.inputs.ListerSourcesInput;
import com.sodepa.erp.budgetaire.source.application.inputs.ModifierSourceInput;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.SourceFinancementAdapter;
import com.sodepa.erp.budgetaire.source.infrastructure.adapter.regles.RegleCreationSource;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.SourceFinancementEntity;
import com.sodepa.erp.budgetaire.source.infrastructure.entities.TypeSourceFinancement;
import com.sodepa.erp.budgetaire.source.infrastructure.event.DemandeSourceEvent;
import com.sodepa.erp.budgetaire.source.infrastructure.repo.SourceFinancementRepository;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.MakerCheckerRequestJpaRepo;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.UserData;
import com.sodepa.erp.share.UtilsService;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.share.doublons.GenerateurDeCodes;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Règles de US-BUD-108 pour les sources de financement. */
@ExtendWith(MockitoExtension.class)
class SourceFinancementAdapterTest {

    private static final Clock HORLOGE = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneId.of("Africa/Douala"));
    private static final String CHEF_BUDGET = "11111111-1111-1111-1111-111111111111";
    private static final String VALIDATEUR = "22222222-2222-2222-2222-222222222222";

    @Mock private SourceFinancementRepository sourceRepository;
    @Mock private MakerCheckerRequestJpaRepo demandeRepository;
    @Mock private WorkflowService workflowService;
    @Mock private UtilsService utilsService;
    @Mock private UserRepository utilisateurRepository;
    @Mock private UsageReferentiels usageReferentiels;
    @Mock private WorkflowOperationEnAttenteRepository saisies;
    @Mock private GenerateurDeCodes codes;

    private SourceFinancementAdapter adapter;

    @BeforeEach
    void preparer() {
        adapter = new SourceFinancementAdapter(sourceRepository,
                new CircuitReferentielBudgetaire(demandeRepository, workflowService, utilsService, utilisateurRepository, HORLOGE),
                utilsService, usageReferentiels, HORLOGE, new ControleCreation(demandeRepository, saisies),
                new RegleCreationSource(() -> adapter, sourceRepository), codes);
        lenient().when(demandeRepository.findByEntityPkAndEntityNameAndStatusOrderByCreatedAtDesc(anyString(), any(), any()))
                .thenReturn(List.of());
    }

    /** Identifiant d'une source du jeu d'essai, stable d'un appel à l'autre. */
    private static UUID id(String code) {
        return UUID.nameUUIDFromBytes(("source-" + code).getBytes());
    }

    private static SourceFinancementEntity source(String code, TypeSourceFinancement type, String bailleur, boolean actif) {
        return SourceFinancementEntity.builder().id(id(code)).code(code)
                .libelle("Source " + code).type(type).bailleur(bailleur).actif(actif)
                .creePar(CHEF_BUDGET).creeLe(HORLOGE.instant()).validePar(VALIDATEUR).valideLe(HORLOGE.instant())
                .version(0L).build();
    }

    private void connecte(String userId) {
        when(utilsService.getCurrentUserData()).thenReturn(new UserData(
                "u", "Utilisateur", userId, Set.of(), "u@sodepa.cm", Set.of(), "s", "jwt", "iam",
                Set.of(), false));
    }

    private static MakerCheckerRequestEntity demande(UUID sourceId, DemandeSourceEvent charge) {
        return MakerCheckerRequestEntity.builder()
                .id(UUID.randomUUID()).entityName(MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT)
                .entityPk(sourceId.toString()).makerId(CHEF_BUDGET).status(MakerCheckerStatus.PENDING)
                .payload(charge.versCharge()).checkerOperationType(charge.operation().typeMakerChecker())
                .createdAt(HORLOGE.instant().minus(1, ChronoUnit.HOURS))
                .expiredAt(HORLOGE.instant().plus(10, ChronoUnit.DAYS)).build();
    }

    private static void assertCode(String code, ApiException e) {
        assertEquals(code, e.getCode());
    }

    @Test
    @DisplayName("Ressources propres : la demande part au maker-checker, sans bailleur ni code")
    void soumetLesRessourcesPropres() {
        UUID demandeId = UUID.randomUUID();
        when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(demandeId);

        SubmissionOutput accuse = adapter.initCreer(
                new CreerSourceInput("Ressources propres", TypeSourceFinancement.RESSOURCES_PROPRES, " ", null));

        assertEquals(demandeId, accuse.requestId());
        verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT);
        verify(workflowService).submitChange(eq(MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT),
                eq(accuse.entityId().toString()),
                eq(Map.of("operation", "CREER", "libelle", "Ressources propres", "type", "RESSOURCES_PROPRES")),
                eq(MakerCheckerOperationType.CREATE), isNull(), any());
    }

    @Test
    @DisplayName("Un partenaire sans bailleur nommé est refusé, sous le champ du bailleur")
    void refuseUnPartenaireSansBailleur() {
        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> adapter.initCreer(
                new CreerSourceInput("Financement BAD", TypeSourceFinancement.PARTENAIRE, null, null)));

        assertCode("BAILLEUR_OBLIGATOIRE", e);
        assertEquals("bailleur", e.getVerification().constats().getFirst().champ());
        verifyNoInteractions(workflowService);
    }

    @Test
    @DisplayName("Le bailleur d'un partenaire ne s'efface pas")
    void refuseDEffacerLeBailleurDUnPartenaire() {
        SourceFinancementEntity s = source("BAD", TypeSourceFinancement.PARTENAIRE, "Banque africaine de développement", true);
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));

        RequeteInvalideException e = assertThrows(RequeteInvalideException.class,
                () -> adapter.initModifier(new ModifierSourceInput(s.getId(), "Financement BAD", null)));

        assertCode("BAILLEUR_OBLIGATOIRE", e);
    }

    @Test
    @DisplayName("Le journal garde le libellé et le bailleur remplacés")
    void gardeLesValeursRemplacees() {
        SourceFinancementEntity s = source("BAD", TypeSourceFinancement.PARTENAIRE, "BAD", true);
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));

        adapter.initModifier(new ModifierSourceInput(s.getId(), "Financement BAD", "Banque africaine de développement"));

        verify(workflowService).submitChange(MakerCheckerEntityName.BUDGET_SOURCE_FINANCEMENT, s.getId().toString(),
                Map.of("operation", "MODIFIER", "libelle", "Financement BAD",
                        "bailleur", "Banque africaine de développement",
                        "avant", Map.of("libelle", s.getLibelle(), "bailleur", "BAD")),
                MakerCheckerOperationType.UPDATE);
    }

    @Test
    @DisplayName("Une source qui finance des lignes d'un exercice en cours ne se désactive pas")
    void refuseUneSourceUtilisee() {
        SourceFinancementEntity s = source("RP", TypeSourceFinancement.RESSOURCES_PROPRES, null, true);
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));
        when(usageReferentiels.sourceUtilisee(s.getId())).thenReturn(true);

        ConflitMetierException e = assertThrows(ConflitMetierException.class,
                () -> adapter.initDesactiver(new ChangerEtatInput(s.getId(), "Plus utilisée")));

        assertCode("SOURCE_UTILISEE", e);
    }

    @Test
    @DisplayName("Une source active ne se réactive pas")
    void refuseDeReactiverUneSourceActive() {
        SourceFinancementEntity s = source("RP", TypeSourceFinancement.RESSOURCES_PROPRES, null, true);
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));

        ConflitMetierException e = assertThrows(ConflitMetierException.class,
                () -> adapter.initReactiver(new ChangerEtatInput(s.getId(), null)));

        assertCode("SOURCE_DEJA_ACTIVE", e);
    }

    @Test
    @DisplayName("Validation d'une création : la source naît active, avec auteur et validateur")
    void valideUneCreation() {
        UUID sourceId = id("BAD");
        MakerCheckerRequestEntity demande = demande(sourceId, DemandeSourceEvent.creation(
                "BAD", "Financement BAD", TypeSourceFinancement.PARTENAIRE, "Banque africaine de développement"));
        when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
        connecte(VALIDATEUR);

        adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

        ArgumentCaptor<SourceFinancementEntity> creee = ArgumentCaptor.forClass(SourceFinancementEntity.class);
        verify(sourceRepository).saveAndFlush(creee.capture());
        SourceFinancementEntity s = creee.getValue();
        assertEquals("BAD", s.getCode());
        assertEquals("Banque africaine de développement", s.getBailleur());
        assertTrue(s.isActif());
        assertEquals(VALIDATEUR, s.getValidePar());
        verify(workflowService).update(demande.getId(), MakerCheckerStatus.ACCEPTED, null, VALIDATEUR);
    }

    @Test
    @DisplayName("Libellé déjà porté : doublon probable, 409 sans motif ; avec un motif, la demande part signalée")
    void signaleUnLibelleExistant() {
        when(sourceRepository.memeLibelle("ressources propres"))
                .thenReturn(List.<Object[]>of(new Object[]{UUID.randomUUID().toString(), "SF-2026-0001 — Ressources propres"}));

        CreationContesteeException e = assertThrows(CreationContesteeException.class, () -> adapter.initCreer(
                new CreerSourceInput("RESSOURCES  propres", TypeSourceFinancement.RESSOURCES_PROPRES, null, null)));
        assertCode(com.sodepa.erp.share.doublons.Constat.DOUBLON_PROBABLE, e);
        assertEquals(409, e.getStatus().value());
        assertEquals("libelle", e.getVerification().constats().getFirst().champ());
        verifyNoInteractions(workflowService);

        when(workflowService.submitChange(any(), anyString(), any(), any(), any(), any())).thenReturn(UUID.randomUUID());
        adapter.initCreer(new CreerSourceInput("Ressources propres", TypeSourceFinancement.RESSOURCES_PROPRES, null,
                "Fonds propres du ranch, à distinguer"));
        ArgumentCaptor<com.sodepa.erp.share.doublons.SignalementDoublon> doublon =
                ArgumentCaptor.forClass(com.sodepa.erp.share.doublons.SignalementDoublon.class);
        verify(workflowService).submitChange(any(), anyString(), any(), any(), isNull(), doublon.capture());
        assertEquals("ressources propres", doublon.getValue().cle());
        assertEquals("Fonds propres du ranch, à distinguer", doublon.getValue().motif());
    }

    @Test
    @DisplayName("La vérification rend les constats sans rien écrire")
    void verifierCreationNEcritRien() {
        com.sodepa.erp.share.doublons.VerificationCreation verification = adapter.verifierCreation(
                new CreerSourceInput(" ", null, null, null));

        assertEquals(List.of("libelle", "type"), verification.constats().stream()
                .map(com.sodepa.erp.share.doublons.Constat::champ).toList());
        verify(utilsService).hasPermission(Permissions.INIT_CREATE_BUDGET_SOURCE_FINANCEMENT);
        verifyNoInteractions(workflowService);
        verify(sourceRepository, org.mockito.Mockito.never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("Validation d'une demande sans code : la source reçoit SF-AAAA-NNNN")
    void attribueLeCodeALaCreation() {
        UUID sourceId = UUID.randomUUID();
        MakerCheckerRequestEntity demande = demande(sourceId, DemandeSourceEvent.creation(
                null, "Financement BAD", TypeSourceFinancement.PARTENAIRE, "Banque africaine de développement"));
        when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
        connecte(VALIDATEUR);
        when(codes.attribuer(eq("SF"), eq("seq_code_source_financement"), any(), any(), eq(4)))
                .thenReturn("SF-2026-0003");

        adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

        ArgumentCaptor<SourceFinancementEntity> creee = ArgumentCaptor.forClass(SourceFinancementEntity.class);
        verify(sourceRepository).saveAndFlush(creee.capture());
        assertEquals("SF-2026-0003", creee.getValue().getCode());
        assertEquals(sourceId, creee.getValue().getId());
    }

    @Test
    @DisplayName("Validation d'une désactivation : la source devient inactive et garde le motif")
    void valideUneDesactivation() {
        SourceFinancementEntity s = source("RP", TypeSourceFinancement.RESSOURCES_PROPRES, null, true);
        MakerCheckerRequestEntity demande = demande(s.getId(),
                DemandeSourceEvent.changementEtat(OperationReferentiel.DESACTIVER, "Plus utilisée"));
        when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));
        connecte(VALIDATEUR);

        adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null));

        assertFalse(s.isActif());
        assertEquals("Plus utilisée", s.getMotifDesactivation());
        verify(sourceRepository).saveAndFlush(s);
    }

    @Test
    @DisplayName("Un rejet motivé ne crée rien")
    void rejet() {
        UUID sourceId = id("RP");
        MakerCheckerRequestEntity demande = demande(sourceId, DemandeSourceEvent.creation(
                "RP", "Ressources propres", TypeSourceFinancement.RESSOURCES_PROPRES, null));
        when(demandeRepository.findById(demande.getId())).thenReturn(Optional.of(demande));
        connecte(VALIDATEUR);

        adapter.decider(new DeciderDemandeInput(demande.getId(), MakerCheckerStatus.REJECTED, "Doublon"));

        verifyNoInteractions(sourceRepository);
        verify(workflowService).update(demande.getId(), MakerCheckerStatus.REJECTED, "Doublon", VALIDATEUR);
    }

    // ─── Noms des acteurs (#169) ────────────────────────────────────────────

    @Test
    @DisplayName("Liste de 25 sources : les noms de leurs auteurs et validateurs sont lus en une seule fois")
    void nomsParLot() {
        when(utilisateurRepository.findAllById(Set.of(UUID.fromString(CHEF_BUDGET), UUID.fromString(VALIDATEUR))))
                .thenReturn(List.of(
                        UtilisateurEntity.builder().id(UUID.fromString(CHEF_BUDGET)).prenom("Awa").nom("Mbarga").build(),
                        UtilisateurEntity.builder().id(UUID.fromString(VALIDATEUR)).prenom("Paul").nom("Ndzana").build()));
        List<SourceFinancementEntity> page = java.util.stream.IntStream.range(0, 25)
                .mapToObj(i -> source("SF-" + i, TypeSourceFinancement.SUBVENTION, null, true)).toList();
        when(sourceRepository.rechercher(any(), anyBoolean(), any()))
                .thenReturn(new PageImpl<>(page, PageRequest.of(0, 25), 25));

        var sources = adapter.lister(new ListerSourcesInput(PageRequest.of(0, 25), null, false)).content();

        assertThat(sources).hasSize(25).allSatisfy(s -> {
            assertThat(s.creePar()).isEqualTo(CHEF_BUDGET);
            assertThat(s.creeParNom()).isEqualTo("Awa Mbarga");
            assertThat(s.valideParNom()).isEqualTo("Paul Ndzana");
            assertThat(s.modifieParNom()).isNull();
        });
        verify(utilisateurRepository, times(1)).findAllById(any());
    }

    @Test
    @DisplayName("Un auteur introuvable ou technique reste sans nom, sans erreur")
    void auteurIntrouvable() {
        SourceFinancementEntity s = source("RP", TypeSourceFinancement.RESSOURCES_PROPRES, null, true)
                .toBuilder().creePar("SYSTEME").modifiePar(CHEF_BUDGET).build();
        when(sourceRepository.findById(s.getId())).thenReturn(Optional.of(s));
        when(utilisateurRepository.findAllById(any())).thenReturn(List.of());

        var fiche = adapter.consulter(s.getId());

        assertThat(fiche.creePar()).isEqualTo("SYSTEME");
        assertThat(fiche.creeParNom()).isNull();
        assertThat(fiche.modifieParNom()).isNull();
    }
}
