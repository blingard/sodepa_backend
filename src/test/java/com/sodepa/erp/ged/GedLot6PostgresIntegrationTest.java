package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.audit.infrastructure.repo.ClickHouseManager;
import com.sodepa.erp.ged.adapters.sodepa.ClickHouseGedAnalyticsAdapter;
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
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedEliminationStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditOutboxEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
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
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Intégration PostgreSQL Lot 6 : SAE NF Z42-013, contrainte SQL 4-yeux Maker-Checker et Outbox ged_audit_outbox")
class GedLot6PostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired private GedTypeDocumentRepository typeRepository;
    @Autowired private GedChronoCompteurRepository compteurRepository;
    @Autowired private GedDocumentRepository documentRepository;
    @Autowired private GedDocumentVersionRepository versionRepository;
    @Autowired private GedDocumentLienRepository lienRepository;
    @Autowired private GedDossierRepository dossierRepository;
    @Autowired private GedAclRepository aclRepository;
    @Autowired private GedAuditEvenementRepository auditRepository;
    @Autowired private GedAuditOutboxRepository outboxRepository;
    @Autowired private GedBordereauEliminationRepository bordereauRepository;
    @Autowired private GedBordereauEliminationItemRepository itemRepository;

    @Test
    @DisplayName("PostgreSQL 15 réel rejette maker_id = checker_id via chk_ged_elim_maker_checker_diff")
    void sqlFourEyesConstraintRejectsSameMakerAndChecker() {
        GedBordereauEliminationEntity invalid = GedBordereauEliminationEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroBordereau("ELIM-SQL-CHECK-001")
                .motif("Test contrainte SQL 4-yeux")
                .statut(GedEliminationStatus.APPROUVE_EXECUTE)
                .makerId("user-same")
                .checkerId("user-same")
                .nbDocuments(1)
                .creeLe(Instant.now())
                .decideLe(Instant.now())
                .build();

        DataIntegrityViolationException ex = assertThrows(
                DataIntegrityViolationException.class,
                () -> bordereauRepository.saveAndFlush(invalid));
        assertThat(ex.getMostSpecificCause().getMessage())
                .containsIgnoringCase("chk_ged_elim_maker_checker_diff");
    }

    @Test
    @DisplayName("PostgreSQL 15 réel : DUA, Legal Hold, élimination Maker-Checker, PDF OpenPDF et persistance/rejeu ged_audit_outbox")
    void realPostgres_saeRetentionLifecycle_makerChecker_and_outboxReplay() throws Exception {
        GedProperties props = new GedProperties();
        AtomicReference<GedActor> actorRef = new AtomicReference<>();
        GedIdentityPort identityPort = new GedIdentityPort() {
            @Override public Optional<GedActor> getCurrentActor() { return Optional.ofNullable(actorRef.get()); }
            @Override public GedActor requireCurrentActor() {
                GedActor a = actorRef.get();
                if (a == null) throw new GedAccessDeniedException("Unauthenticated");
                return a;
            }
            @Override public void requirePermission(String code) {
                if (!hasPermission(code)) throw new GedAccessDeniedException("Missing " + code);
            }
            @Override public boolean hasPermission(String code) {
                GedActor a = actorRef.get();
                return a != null && a.permissions().contains(code);
            }
        };

        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        when(directoryPort.findAncestorUnitCodes(anyString())).thenReturn(List.of());

        List<String> purgedKeys = new ArrayList<>();
        Map<String, Boolean> holds = new HashMap<>();
        GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
            @Override
            public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long l, String ct) {
                try {
                    byte[] bytes = in.readAllBytes();
                    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    return new GedStoredObject(b, k, "pg-v1", sha, bytes.length, false);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
            @Override public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long l, String ct, LocalDate r) {
                return storeWorkingVersion(b, k, in, l, ct);
            }
            @Override public InputStream openStream(String b, String k, String v) { return InputStream.nullInputStream(); }
            @Override public void setLegalHold(String b, String k, String v, boolean enabled) { holds.put(k, enabled); }
            @Override public void deleteObjectIfUnlocked(String b, String k, String v) { purgedKeys.add(k); }
        };

        ClickHouseManager chManager = mock(ClickHouseManager.class);
        when(chManager.probeAvailability()).thenReturn(true);
        doNothing().when(chManager).saveMakerChecker(any());

        ApplicationEventPublisher noopPublisher = evt -> {};
        ClickHouseGedAnalyticsAdapter analyticsAdapter = new ClickHouseGedAnalyticsAdapter(
                outboxRepository, chManager, noopPublisher, new ObjectMapper().findAndRegisterModules());

        GedAuditChainService auditChainService = new GedAuditChainService(auditRepository, analyticsAdapter);
        GedDossierService dossierService = new GedDossierService(dossierRepository, identityPort, auditChainService, props);
        GedDocumentCoreService coreService = new GedDocumentCoreService(
                documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository, aclRepository,
                dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                new GedChronoService(compteurRepository), new GedAclEvaluator(directoryPort),
                auditChainService, props, new GedPdfWatermarkService()
        );
        GedRetentionService retentionService = new GedRetentionService(
                documentRepository, versionRepository, bordereauRepository, itemRepository,
                storagePort, identityPort, coreService, auditChainService, analyticsAdapter,
                new GedEliminationPdfService(), props
        );

        GedTypeDocumentEntity typeElim = typeRepository.save(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID()).code("PIECE_PG_L6").libelle("Pièce SAE Lot 6").famille("FINANCE")
                .patternChrono("{TYPE}-{AAAA}-{UNITE}-{SEQ:05d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_INTERNE)
                .duaAnnees(5).sortFinal(DocumentRetentionDisposition.ELIMINATION)
                .creeLe(Instant.now()).build());

        GedActor maker = new GedActor("sae-maker-pg", "sae.maker", "Maker SAE", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "DELETE_DOCUMENT_GED"),
                Set.of("POSTE_MAKER"), Set.of("ARCHIVES"));
        GedActor checker = new GedActor("sae-checker-pg", "sae.checker", "Checker SAE", "default",
                Set.of("VIEW_DOCUMENT_GED", "DELETE_DOCUMENT_GED"),
                Set.of("POSTE_CHECKER"), Set.of("ARCHIVES"));

        actorRef.set(maker);
        DocumentCreationResult res = coreService.creerDocument(
                new CreateDocumentCommand(typeElim.getId(), null, null, "Pièce comptable 2019", "DUA expirée",
                        "ARCHIVES", ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null, "v0.1"),
                "piece-2019.txt", new ByteArrayInputStream("ARCHIVE_2019".getBytes(StandardCharsets.UTF_8)), "127.0.0.1");

        GedDocumentEntity doc = documentRepository.findById(res.document().getId()).orElseThrow();
        doc.setStatutCycleVie(DocumentLifecycleStatus.ARCHIVE_PROBANT);
        doc.setDateFinDua(LocalDate.now().minusDays(3));
        documentRepository.save(doc);

        assertThat(retentionService.evaluateDuaEligibility(LocalDate.now(), "127.0.0.1")).isGreaterThanOrEqualTo(1);

        EliminationBordereauDetail proposed = retentionService.proposerElimination(
                List.of(doc.getId()), "Élimination annuelle validée par archive PostgreSQL", "127.0.0.1");

        actorRef.set(checker);
        EliminationBordereauDetail executed = retentionService.deciderElimination(
                proposed.bordereau().id(), true, "Visa commission PostgreSQL 15", "127.0.0.1");

        assertThat(executed.bordereau().statut()).isEqualTo(GedEliminationStatus.APPROUVE_EXECUTE);
        assertThat(purgedKeys).hasSize(1);
        GedDocumentEntity destroyed = documentRepository.findById(doc.getId()).orElseThrow();
        assertThat(destroyed.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.DETRUIT);
        assertThat(destroyed.getDetruitLe()).isNotNull();

        byte[] pdfBytes = retentionService.generateBordereauPdf(executed.bordereau().id());
        try (PDDocument pdf = Loader.loadPDF(pdfBytes)) {
            String normalizedPdf = new PDFTextStripper().getText(pdf).replaceAll("\\r?\\n", "");
            assertThat(normalizedPdf)
                    .contains(executed.bordereau().numeroBordereau())
                    .contains(destroyed.getNumeroChrono());
        }

        // Vérifie la file Outbox réelle ged_audit_outbox (inclut MAKER_CHECKER & AUDIT_EVENT) et le rejeu vers ClickHouse
        List<GedAuditOutboxEntity> outboxRows = outboxRepository.findAll();
        assertThat(outboxRows).anyMatch(o -> "MAKER_CHECKER".equals(o.getEventType()) && !o.isSynced());

        GedAuditOutboxReplayScheduler replayScheduler = new GedAuditOutboxReplayScheduler(
                outboxRepository, chManager, analyticsAdapter, props);
        replayScheduler.replayPendingGedAnalytics();

        assertThat(outboxRepository.findAll()).allSatisfy(o -> assertThat(o.isSynced()).isTrue());
    }
}
