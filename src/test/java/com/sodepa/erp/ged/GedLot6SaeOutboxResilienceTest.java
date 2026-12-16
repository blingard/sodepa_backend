package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.ged.adapters.sodepa.ClickHouseGedAnalyticsAdapter;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditOutboxCreatedEvent;
import com.sodepa.erp.ged.adapters.sodepa.GedAuditOutboxReplayScheduler;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService.CreateDocumentCommand;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService.DocumentCreationResult;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedEliminationPdfService;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedPdfWatermarkService;
import com.sodepa.erp.ged.core.application.GedRetentionService;
import com.sodepa.erp.ged.core.application.GedRetentionService.EliminationBordereauDetail;
import com.sodepa.erp.ged.core.application.GedRetentionService.SaeEligibleDocumentItem;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationItemEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditOutboxRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedBordereauEliminationItemRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedBordereauEliminationRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.presentation.rest.GedSaeRetentionController;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("GED Lot 6 — SAE Élimination Maker-Checker, Legal Hold WORM, OpenPDF & Résilience Outbox ClickHouse")
class GedLot6SaeOutboxResilienceTest {

    @Test
    @DisplayName("SAE NF Z42-013 : éligibilité DUA, protection CONSERVATION_DEFINITIVE, Legal Hold WORM et séparation Maker != Checker avant purge MinIO")
    void saeRetention_legalHold_makerChecker_pdf_and_physicalPurge() throws Exception {
        Fixture f = new Fixture();

        GedActor maker = saeActor("maker-1", "M. Maker SAE", "ARCHIVES");
        GedActor checker = saeActor("checker-2", "Mme Checker DAAF", "ARCHIVES");
        f.setActor(maker);

        GedTypeDocumentEntity typeElim = f.saveType("FACTURE_FOURN_L6", "Facture archivée", DocumentRetentionDisposition.ELIMINATION);
        GedTypeDocumentEntity typeDef = f.saveType("ACTE_FONDATEUR_L6", "Acte définitif", DocumentRetentionDisposition.CONSERVATION_DEFINITIVE);

        DocumentCreationResult elimRes1 = f.coreService.creerDocument(
                new CreateDocumentCommand(typeElim.getId(), null, null, "Facture échue 2020-A", "DUA échue",
                        "ARCHIVES", ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null, "v0.1"),
                "facture-2020-a.txt", new ByteArrayInputStream("FACTURE_A".getBytes(StandardCharsets.UTF_8)), "10.0.0.1");
        DocumentCreationResult elimRes2 = f.coreService.creerDocument(
                new CreateDocumentCommand(typeElim.getId(), null, null, "Facture contentieux 2020-B", "À geler",
                        "ARCHIVES", ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null, "v0.1"),
                "facture-2020-b.txt", new ByteArrayInputStream("FACTURE_B".getBytes(StandardCharsets.UTF_8)), "10.0.0.1");
        DocumentCreationResult defRes = f.coreService.creerDocument(
                new CreateDocumentCommand(typeDef.getId(), null, null, "Statuts SODEPA", "Conservation perpétuelle",
                        "ARCHIVES", ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null, "v0.1"),
                "statuts.txt", new ByteArrayInputStream("STATUTS".getBytes(StandardCharsets.UTF_8)), "10.0.0.1");

        // Passage simulé à ARCHIVE_PROBANT WORM avec DUA échue hier
        LocalDate yesterday = LocalDate.now().minusDays(1);
        for (UUID id : List.of(elimRes1.document().getId(), elimRes2.document().getId(), defRes.document().getId())) {
            GedDocumentEntity doc = f.docs.get(id);
            doc.setStatutCycleVie(DocumentLifecycleStatus.ARCHIVE_PROBANT);
            doc.setDateFinDua(yesterday);
            GedDocumentVersionEntity ver = f.versions.get(doc.getVersionCouranteId());
            ver.setBucketS3(f.props.getStorage().getBucketArchives());
            ver.setEstWormVerrouille(true);
            ver.setTexteExtrait("Contenu indexé confidentiel DUA");
        }

        // Legal Hold actif sur doc2 -> bloque son passage ELIMINABLE + appelle storagePort.setLegalHold(..., true)
        SaeEligibleDocumentItem held = f.retentionService.setLegalHold(
                elimRes2.document().getId(), true, "Contentieux fournisseur en cours n°2026-09", "10.0.0.1");
        assertThat(held.legalHold()).isTrue();
        assertThat(f.legalHoldCalls).containsEntry(f.versions.get(elimRes2.versionInitiale().getId()).getS3ObjectKey(), true);

        // Évaluation DUA : seul doc1 (ELIMINATION sans Legal Hold) devient ELIMINABLE ; doc3 (CONSERVATION_DEFINITIVE) reste protégé
        int marked = f.retentionService.evaluateDuaEligibility(LocalDate.now(), "10.0.0.1");
        assertThat(marked).isEqualTo(1);
        assertThat(f.docs.get(elimRes1.document().getId()).getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.ELIMINABLE);
        assertThat(f.docs.get(elimRes2.document().getId()).getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.ARCHIVE_PROBANT);
        assertThat(f.docs.get(defRes.document().getId()).getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.ARCHIVE_PROBANT);

        // Tentative de proposer un bordereau incluant un document CONSERVATION_DEFINITIVE -> refus
        assertThrows(GedValidationException.class, () -> f.retentionService.proposerElimination(
                List.of(defRes.document().getId()), "Tentative élimination interdite", "10.0.0.1"));

        // Maker propose le bordereau sur doc1 -> emit GedMakerCheckerEvent(checkerId=null)
        EliminationBordereauDetail proposed = f.retentionService.proposerElimination(
                List.of(elimRes1.document().getId()), "Campagne d'élimination triennale archives échues", "10.0.0.1");
        assertThat(proposed.bordereau().statut()).isEqualTo(GedEliminationStatus.PROPOSE);
        assertThat(proposed.bordereau().makerId()).isEqualTo("maker-1");
        assertThat(f.makerCheckerEvents).hasSize(1);
        assertThat(f.makerCheckerEvents.get(0).checkerId()).isNull();

        // Doublon sur un document déjà dans un bordereau PROPOSE -> refus
        assertThrows(GedValidationException.class, () -> f.retentionService.proposerElimination(
                List.of(elimRes1.document().getId()), "Doublon proposé", "10.0.0.1"));

        // Auto-approbation par le Maker -> GedAccessDeniedException + audit échec
        assertThrows(GedAccessDeniedException.class, () -> f.retentionService.deciderElimination(
                proposed.bordereau().id(), true, "Auto-approbation interdite", "10.0.0.1"));
        assertThat(f.audits).anyMatch(a -> "SAE_ELIMINATION_SELF_APPROVAL_DENIED".equals(a.getAction()));

        // Si un Legal Hold est posé entre-temps avant validation Checker -> blocage atomique + rollback statut ELIMINABLE
        f.setActor(checker);
        f.retentionService.setLegalHold(elimRes1.document().getId(), true, "Réquisition judiciaire urgente", "10.0.0.2");
        assertThrows(GedValidationException.class, () -> f.retentionService.deciderElimination(
                proposed.bordereau().id(), true, "Approuvé malgré gel", "10.0.0.2"));
        assertThat(f.deletedObjectKeys).isEmpty();

        // Levée du Legal Hold + re-évaluation DUA -> Checker rejette ce premier bordereau
        f.retentionService.setLegalHold(elimRes1.document().getId(), false, "Ordonnance de mainlevée reçue", "10.0.0.2");
        assertThat(f.retentionService.evaluateDuaEligibility(LocalDate.now(), "10.0.0.2")).isEqualTo(1);
        EliminationBordereauDetail rejected = f.retentionService.deciderElimination(
                proposed.bordereau().id(), false, "Référencement à compléter par le service versant", "10.0.0.2");
        assertThat(rejected.bordereau().statut()).isEqualTo(GedEliminationStatus.REJETE);
        assertThat(rejected.bordereau().checkerId()).isEqualTo("checker-2");
        assertThat(f.deletedObjectKeys).isEmpty();

        // Nouvelle proposition par Maker puis approbation Checker -> purge MinIO + DETRUIT + index delete + PDF OpenPDF + MakerChecker
        f.setActor(maker);
        EliminationBordereauDetail proposed2 = f.retentionService.proposerElimination(
                List.of(elimRes1.document().getId()), "Bordereau consolidé après mainlevée", "10.0.0.1");

        f.setActor(checker);
        EliminationBordereauDetail approved = f.retentionService.deciderElimination(
                proposed2.bordereau().id(), true, "Conforme visa Commission d'élimination 2026", "10.0.0.2");
        assertThat(approved.bordereau().statut()).isEqualTo(GedEliminationStatus.APPROUVE_EXECUTE);
        assertThat(approved.bordereau().checkerId()).isEqualTo("checker-2");
        assertThat(approved.bordereau().nbVersionsPurgees()).isEqualTo(1);
        assertThat(approved.bordereau().bordereauPdfSha256()).hasSize(64);
        assertThat(approved.items().get(0).purgeEffectuee()).isTrue();
        assertThat(f.deletedObjectKeys).hasSize(1);
        assertThat(f.docs.get(elimRes1.document().getId()).getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.DETRUIT);
        assertThat(f.docs.get(elimRes1.document().getId()).getDetruitLe()).isNotNull();
        assertThat(f.versions.get(elimRes1.versionInitiale().getId()).getTexteExtrait()).isNull();
        assertThat(f.publishedEvents).anyMatch(e ->
                e instanceof GedDocumentIndexEvent evt && evt.documentId().equals(elimRes1.document().getId()) && evt.deleted());

        // Certificat PDF OpenPDF valide contenant le numéro de bordereau et les 2 identités Maker / Checker
        GedSaeRetentionController controller = new GedSaeRetentionController(f.retentionService);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.2");
        assertThat(controller.listBordereaux().getBody()).hasSize(2);
        byte[] pdfBytes = controller.downloadBordereauPdf(approved.bordereau().id()).getBody();
        assertThat(pdfBytes).isNotNull();
        try (PDDocument pdf = Loader.loadPDF(pdfBytes)) {
            String normalizedPdf = new PDFTextStripper().getText(pdf).replaceAll("\\r?\\n", "");
            assertThat(normalizedPdf)
                    .contains(approved.bordereau().numeroBordereau())
                    .contains("maker-1")
                    .contains("checker-2")
                    .contains(f.docs.get(elimRes1.document().getId()).getNumeroChrono());
        }
        assertThat(f.makerCheckerEvents.get(f.makerCheckerEvents.size() - 1).checkerId()).isEqualTo("checker-2");
    }

    @Test
    @DisplayName("Résilience ClickHouse réelle : arrêt ClickHouse -> circuit breaker + Outbox ged_audit_outbox (4 types dont MAKER_CHECKER) -> rejeu complet")
    void clickHouseOutage_opensCircuitBreaker_queuesAllFourEventTypesInOutbox_thenReplaysOnRecovery() throws Exception {
        // Port TCP libre immédiatement fermé pour garantir ECONNREFUSED déterministe
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }

        ClickHouseManager failingCh = new ClickHouseManager();
        ReflectionTestUtils.setField(failingCh, "clickhouseUrl",
                "jdbc:ch://127.0.0.1:" + closedPort + "/default?connect_timeout=1&socket_timeout=1");
        ReflectionTestUtils.setField(failingCh, "clickhouseUsername", "default");
        ReflectionTestUtils.setField(failingCh, "clickhousePassword", "");

        Map<UUID, GedAuditOutboxEntity> outboxStore = new LinkedHashMap<>();
        GedAuditOutboxRepository outboxRepo = mock(GedAuditOutboxRepository.class);
        when(outboxRepo.save(any(GedAuditOutboxEntity.class))).thenAnswer(inv -> {
            GedAuditOutboxEntity e = inv.getArgument(0);
            outboxStore.put(e.getId(), e);
            return e;
        });
        when(outboxRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(outboxStore.get(inv.<UUID>getArgument(0))));
        when(outboxRepo.findBySyncedFalseAndRetryCountLessThanOrderByCreatedAtAsc(anyInt(), any(Pageable.class)))
                .thenAnswer(inv -> outboxStore.values().stream()
                        .filter(e -> !e.isSynced() && e.getRetryCount() < inv.<Integer>getArgument(0))
                        .toList());

        List<GedAuditOutboxCreatedEvent> publishedOutboxEvents = new ArrayList<>();
        ApplicationEventPublisher publisher = evt -> {
            if (evt instanceof GedAuditOutboxCreatedEvent o) {
                publishedOutboxEvents.add(o);
            }
        };
        ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

        ClickHouseGedAnalyticsAdapter outageAdapter = new ClickHouseGedAnalyticsAdapter(
                outboxRepo, failingCh, publisher, objectMapper);

        // 1. Les opérations GED/SAE ne sont jamais bloquées quand ClickHouse est tombé
        outageAdapter.recordAuditEvent(new GedAuditAnalyticsPort.GedAnalyticsAuditEvent(
                UUID.randomUUID(), "default", UUID.randomUUID(), null, "SAE_TEST", "u1", "u1",
                "ARCHIVES", ConfidentialityLevel.CONFIDENTIEL, DocumentLifecycleStatus.ELIMINABLE,
                false, true, "127.0.0.1", Map.of("k", "v"), Instant.now()));
        outageAdapter.recordCourrierMetric(new GedAuditAnalyticsPort.GedCourrierMetricEvent(
                UUID.randomUUID(), "default", UUID.randomUUID(), UUID.randomUUID(),
                com.sodepa.erp.ged.core.domain.CourrierSens.ARRIVEE, "SERV_COURRIER", "NORMALE", "A_TEMPS",
                1.0, 4.0, null, Instant.now()));
        outageAdapter.recordStorageSnapshot(new GedAuditAnalyticsPort.GedStorageSnapshotEvent(
                UUID.randomUUID(), "default", LocalDate.now(), "NOTE_SERVICE",
                ConfidentialityLevel.PUBLIC_INTERNE, 10, 12, 1024, 2048, 8, 1, 2, 3, 4));
        outageAdapter.recordMakerCheckerEvent(new GedAuditAnalyticsPort.GedMakerCheckerEvent(
                UUID.randomUUID(), "GED_BORDEREAU_ELIMINATION", UUID.randomUUID().toString(),
                "maker-1", "checker-2", Map.of("numeroBordereau", "ELIM-2026-0001"), Instant.now()));

        assertThat(outboxStore).hasSize(4);
        assertThat(publishedOutboxEvents).hasSize(4);

        // Premier essai de poussée ClickHouse -> échec réseau réel -> ouvre le circuit breaker
        assertThat(outageAdapter.replayOutboxEntry(publishedOutboxEvents.get(0).outboxId())).isFalse();
        assertThat(failingCh.isCircuitOpen()).isTrue();

        // Avec circuit breaker ouvert, l'appel Maker-Checker suivant échoue immédiatement (< 5ms) et préserve l'Outbox
        assertThat(outageAdapter.replayOutboxEntry(publishedOutboxEvents.get(3).outboxId())).isFalse();
        assertThat(outboxStore.values()).allSatisfy(e -> assertThat(e.isSynced()).isFalse());

        // Scheduler tant que ClickHouse est down -> probeAvailability() == false -> reste sainement en Outbox
        GedAuditOutboxReplayScheduler downScheduler = new GedAuditOutboxReplayScheduler(
                outboxRepo, failingCh, outageAdapter, new GedProperties());
        downScheduler.replayPendingGedAnalytics();
        assertThat(outboxStore.values()).allSatisfy(e -> assertThat(e.isSynced()).isFalse());

        // 2. Reprise ClickHouse -> le scheduler rejoue intégralement les 4 événements (y compris MAKER_CHECKER)
        ClickHouseManager recoveredCh = mock(ClickHouseManager.class);
        when(recoveredCh.probeAvailability()).thenReturn(true);
        doNothing().when(recoveredCh).saveMakerChecker(any());

        ClickHouseGedAnalyticsAdapter recoveryAdapter = new ClickHouseGedAnalyticsAdapter(
                outboxRepo, recoveredCh, publisher, objectMapper);
        GedAuditOutboxReplayScheduler recoveryScheduler = new GedAuditOutboxReplayScheduler(
                outboxRepo, recoveredCh, recoveryAdapter, new GedProperties());

        recoveryScheduler.replayPendingGedAnalytics();

        assertThat(outboxStore.values()).allSatisfy(e -> {
            assertThat(e.isSynced()).isTrue();
            assertThat(e.getSyncedAt()).isNotNull();
            assertThat(e.getLastError()).isNull();
        });
        verify(recoveredCh, times(1)).saveGedAuditEvent(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(Boolean.class), any(Boolean.class), any(), any(), any());
        verify(recoveredCh, times(1)).saveGecCourrierMetric(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
        verify(recoveredCh, times(1)).saveGedStorageSnapshot(
                any(), any(), any(), any(), any(), any(Long.class), any(Long.class), any(Long.class), any(Long.class),
                any(Long.class), any(Long.class), any(Long.class), any(Long.class), any(Long.class));
        verify(recoveredCh, times(1)).saveMakerChecker(any());
    }

    private static GedActor saeActor(String userId, String displayName, String unit) {
        return new GedActor(
                userId, userId, displayName, "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "DELETE_DOCUMENT_GED"),
                Set.of("POSTE_ARCHIVISTE"), Set.of(unit)
        );
    }

    private static final class Fixture {
        final GedProperties props = new GedProperties();
        final Map<UUID, GedTypeDocumentEntity> types = new LinkedHashMap<>();
        final Map<UUID, GedDocumentEntity> docs = new LinkedHashMap<>();
        final Map<UUID, GedDocumentVersionEntity> versions = new LinkedHashMap<>();
        final Map<UUID, GedDocumentLienEntity> liens = new LinkedHashMap<>();
        final Map<UUID, GedAclEntity> acls = new LinkedHashMap<>();
        final Map<UUID, GedBordereauEliminationEntity> bordereaux = new LinkedHashMap<>();
        final Map<UUID, GedBordereauEliminationItemEntity> elimItems = new LinkedHashMap<>();
        final Map<String, GedChronoCompteurEntity> compteurs = new LinkedHashMap<>();
        final List<GedAuditEvenementEntity> audits = new ArrayList<>();
        final List<GedAuditAnalyticsPort.GedMakerCheckerEvent> makerCheckerEvents = new ArrayList<>();
        final Map<String, Boolean> legalHoldCalls = new LinkedHashMap<>();
        final List<String> deletedObjectKeys = new ArrayList<>();
        final List<Object> publishedEvents = new ArrayList<>();
        final AtomicReference<GedActor> currentActor = new AtomicReference<>();

        final GedDocumentCoreService coreService;
        final GedRetentionService retentionService;

        Fixture() {
            GedIdentityPort identityPort = new GedIdentityPort() {
                @Override public Optional<GedActor> getCurrentActor() { return Optional.ofNullable(currentActor.get()); }
                @Override public GedActor requireCurrentActor() {
                    GedActor a = currentActor.get();
                    if (a == null) throw new GedAccessDeniedException("Unauthenticated");
                    return a;
                }
                @Override public void requirePermission(String code) {
                    if (!hasPermission(code)) throw new GedAccessDeniedException("Missing " + code);
                }
                @Override public boolean hasPermission(String code) {
                    GedActor a = currentActor.get();
                    return a != null && a.permissions().contains(code);
                }
            };

            GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
            when(directoryPort.findAncestorUnitCodes(anyString())).thenReturn(List.of());

            GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
                @Override
                public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long l, String ct) {
                    try {
                        byte[] bytes = in.readAllBytes();
                        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                        return new GedStoredObject(b, k, "v1", sha, bytes.length, false);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }
                @Override public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long l, String ct, LocalDate r) {
                    return storeWorkingVersion(b, k, in, l, ct);
                }
                @Override public InputStream openStream(String b, String k, String v) { return InputStream.nullInputStream(); }
                @Override public void setLegalHold(String b, String k, String v, boolean enabled) {
                    legalHoldCalls.put(k, enabled);
                }
                @Override public void deleteObjectIfUnlocked(String b, String k, String v) {
                    deletedObjectKeys.add(k);
                }
            };

            GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
            when(typeRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(types.get(inv.<UUID>getArgument(0))));

            GedDossierRepository dossierRepo = mock(GedDossierRepository.class);

            GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
            when(docRepo.save(any())).thenAnswer(inv -> {
                GedDocumentEntity d = inv.getArgument(0);
                docs.put(d.getId(), d);
                return d;
            });
            when(docRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(docs.get(id)).filter(d -> d.getTenantId().equals(t));
            });
            when(docRepo.findByTenantId(anyString())).thenAnswer(inv -> new ArrayList<>(docs.values()));
            when(docRepo.findByLegalHoldFalseAndStatutCycleVieInAndDateFinDuaLessThanEqual(any(), any()))
                    .thenAnswer(inv -> {
                        Collection<DocumentLifecycleStatus> sts = inv.getArgument(0);
                        LocalDate ref = inv.getArgument(1);
                        return docs.values().stream()
                                .filter(d -> !d.isLegalHold() && sts.contains(d.getStatutCycleVie())
                                        && d.getDateFinDua() != null && !d.getDateFinDua().isAfter(ref))
                                .toList();
                    });

            GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
            when(verRepo.save(any())).thenAnswer(inv -> {
                GedDocumentVersionEntity v = inv.getArgument(0);
                versions.put(v.getId(), v);
                return v;
            });
            when(verRepo.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(any())).thenAnswer(inv -> {
                UUID did = inv.getArgument(0);
                return versions.values().stream().filter(v -> v.getDocument().getId().equals(did)).toList();
            });
            when(verRepo.findBySha256Hash(anyString())).thenReturn(List.of());

            GedDocumentLienRepository lienRepo = mock(GedDocumentLienRepository.class);
            GedAclRepository aclRepo = mock(GedAclRepository.class);
            when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenAnswer(inv -> new ArrayList<>(acls.values()));

            GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
            when(compteurRepo.findForUpdate(anyString(), any(), anyInt(), anyString())).thenAnswer(inv ->
                    Optional.ofNullable(compteurs.get(inv.getArgument(0) + "|" + inv.getArgument(1) + "|" + inv.getArgument(2) + "|" + inv.getArgument(3))));
            when(compteurRepo.save(any())).thenAnswer(inv -> {
                GedChronoCompteurEntity e = inv.getArgument(0);
                compteurs.put(e.getTenantId() + "|" + e.getTypeDocument().getId() + "|" + e.getAnnee() + "|" + e.getUniteCode(), e);
                return e;
            });

            GedAuditEvenementRepository auditRepo = mock(GedAuditEvenementRepository.class);
            when(auditRepo.findTopByOrderByHorodatageDescIdDesc()).thenAnswer(inv ->
                    audits.isEmpty() ? Optional.empty() : Optional.of(audits.get(audits.size() - 1)));
            when(auditRepo.save(any())).thenAnswer(inv -> {
                GedAuditEvenementEntity e = inv.getArgument(0);
                audits.add(e);
                return e;
            });

            GedBordereauEliminationRepository bRepo = mock(GedBordereauEliminationRepository.class);
            when(bRepo.save(any())).thenAnswer(inv -> {
                GedBordereauEliminationEntity b = inv.getArgument(0);
                bordereaux.put(b.getId(), b);
                return b;
            });
            when(bRepo.findByTenantIdOrderByCreeLeDesc(anyString())).thenAnswer(inv ->
                    bordereaux.values().stream().sorted(Comparator.comparing(GedBordereauEliminationEntity::getCreeLe).reversed()).toList());
            when(bRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> Optional.ofNullable(bordereaux.get(inv.<UUID>getArgument(1))));
            when(bRepo.countByTenantId(anyString())).thenAnswer(inv -> (long) bordereaux.size());
            when(bRepo.existsByTenantIdAndNumeroBordereauIgnoreCase(anyString(), anyString())).thenAnswer(inv -> {
                String n = inv.getArgument(1);
                return bordereaux.values().stream().anyMatch(b -> b.getNumeroBordereau().equalsIgnoreCase(n));
            });

            GedBordereauEliminationItemRepository iRepo = mock(GedBordereauEliminationItemRepository.class);
            when(iRepo.save(any())).thenAnswer(inv -> {
                GedBordereauEliminationItemEntity i = inv.getArgument(0);
                elimItems.put(i.getId(), i);
                return i;
            });
            when(iRepo.findByBordereauIdOrderByNumeroChronoAsc(any())).thenAnswer(inv -> {
                UUID bid = inv.getArgument(0);
                return elimItems.values().stream().filter(i -> i.getBordereauId().equals(bid)).toList();
            });
            when(iRepo.existsAnyDocumentInBordereauWithStatus(any(), any())).thenAnswer(inv -> {
                Collection<UUID> ids = inv.getArgument(0);
                GedEliminationStatus st = inv.getArgument(1);
                return elimItems.values().stream().anyMatch(i ->
                        ids.contains(i.getDocumentId())
                                && bordereaux.get(i.getBordereauId()) != null
                                && bordereaux.get(i.getBordereauId()).getStatut() == st);
            });

            GedAuditAnalyticsPort analyticsPort = new GedAuditAnalyticsPort() {
                @Override public void recordAuditEvent(GedAnalyticsAuditEvent event) {}
                @Override public void recordCourrierMetric(GedCourrierMetricEvent metric) {}
                @Override public void recordStorageSnapshot(GedStorageSnapshotEvent snapshot) {}
                @Override public void recordMakerCheckerEvent(GedMakerCheckerEvent event) { makerCheckerEvents.add(event); }
                @Override public List<Map<String, Object>> queryRecentAuditEvents(String t, int l) { return List.of(); }
                @Override public List<Map<String, Object>> queryCourrierSlaKpis(String u, int l) { return List.of(); }
            };

            GedAuditChainService auditChainService = new GedAuditChainService(auditRepo, analyticsPort);
            GedDossierService dossierService = new GedDossierService(dossierRepo, identityPort, auditChainService, props);
            ApplicationEventPublisher eventPublisher = publishedEvents::add;
            this.coreService = new GedDocumentCoreService(
                    docRepo, verRepo, lienRepo, typeRepo, dossierRepo, aclRepo,
                    dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                    new GedChronoService(compteurRepo), new GedAclEvaluator(directoryPort),
                    auditChainService, props, new GedPdfWatermarkService(), eventPublisher
            );
            this.retentionService = new GedRetentionService(
                    docRepo, verRepo, bRepo, iRepo, storagePort, identityPort,
                    coreService, auditChainService, analyticsPort,
                    new GedEliminationPdfService(), props, eventPublisher
            );
        }

        void setActor(GedActor actor) {
            currentActor.set(actor);
        }

        GedTypeDocumentEntity saveType(String code, String libelle, DocumentRetentionDisposition sort) {
            GedTypeDocumentEntity t = GedTypeDocumentEntity.builder()
                    .id(UUID.randomUUID()).code(code).libelle(libelle).famille("ADMINISTRATIF")
                    .patternChrono("{TYPE}-{AAAA}-{UNITE}-{SEQ:05d}")
                    .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_INTERNE)
                    .duaAnnees(5).sortFinal(sort).creeLe(Instant.now()).build();
            types.put(t.getId(), t);
            return t;
        }
    }
}
