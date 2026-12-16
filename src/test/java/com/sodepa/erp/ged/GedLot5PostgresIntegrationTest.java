package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAclService;
import com.sodepa.erp.ged.core.application.GedAclService.GrantAclCommand;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService.CreateDocumentCommand;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService.DocumentCreationResult;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedDossierService.CreateDossierCommand;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedOcrEngine;
import com.sodepa.erp.ged.core.application.GedOcrProcessingService;
import com.sodepa.erp.ged.core.application.GedOcrProcessingService.OcrVersionStatusResponse;
import com.sodepa.erp.ged.core.application.GedPdfWatermarkService;
import com.sodepa.erp.ged.core.application.GedSearchService;
import com.sodepa.erp.ged.core.application.GedSearchService.PublicSearchPageResult;
import com.sodepa.erp.ged.core.application.GedSearchService.SearchPageResult;
import com.sodepa.erp.ged.core.application.GedStorageSnapshotScheduler;
import com.sodepa.erp.ged.core.application.GedTextExtractorService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.search.OpenSearchGedAdapter;
import com.sodepa.erp.ged.core.infrastructure.search.PostgresGedSearchAdapter;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Intégration PostgreSQL Lot 5 : Liquibase 59.0 OCR, Indexation & Recherche ACL/Public et Snapshots ClickHouse")
class GedLot5PostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired private GedTypeDocumentRepository typeRepository;
    @Autowired private GedChronoCompteurRepository compteurRepository;
    @Autowired private GedDocumentRepository documentRepository;
    @Autowired private GedDocumentVersionRepository versionRepository;
    @Autowired private GedDocumentLienRepository lienRepository;
    @Autowired private GedDossierRepository dossierRepository;
    @Autowired private GedAclRepository aclRepository;
    @Autowired private GedAuditEvenementRepository auditRepository;

    @Test
    @DisplayName("PostgreSQL 15 réel : colonnes OCR v54, recherche plein texte ACL + PUBLIC_EXTERNE et snapshots stockage")
    void realPostgres_ocrColumns_aclFilteredSearch_publicPortal_and_snapshots() throws Exception {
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

        Map<String, byte[]> binaryStore = new HashMap<>();
        GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
            @Override
            public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long l, String ct) {
                try {
                    byte[] bytes = in.readAllBytes();
                    binaryStore.put(b + "|" + k, bytes);
                    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                    return new GedStoredObject(b, k, "pg-v1", sha, bytes.length, false);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
            @Override public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long l, String ct, LocalDate r) {
                return storeWorkingVersion(b, k, in, l, ct);
            }
            @Override public InputStream openStream(String b, String k, String v) {
                return new ByteArrayInputStream(binaryStore.get(b + "|" + k));
            }
            @Override public void setLegalHold(String b, String k, String v, boolean e) {}
            @Override public void deleteObjectIfUnlocked(String b, String k, String v) {}
        };

        GedTypeDocumentEntity typeAccord = typeRepository.save(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID()).code("ACCORD_PG_L5").libelle("Accord Lot 5").famille("JURIDIQUE")
                .patternChrono("{TYPE}-{AAAA}-{UNITE}-{SEQ:05d}")
                .confidentialiteDefaut(ConfidentialityLevel.CONFIDENTIEL)
                .duaAnnees(5).sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .creeLe(Instant.now()).build());
        GedTypeDocumentEntity typeCom = typeRepository.save(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID()).code("COMMUNIQUE_PG_L5").libelle("Communiqué Lot 5").famille("COMMUNICATION")
                .patternChrono("{TYPE}-{AAAA}-{UNITE}-{SEQ:05d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_EXTERNE)
                .duaAnnees(10).sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .creeLe(Instant.now()).build());

        List<GedAuditAnalyticsPort.GedStorageSnapshotEvent> emittedSnapshots = new ArrayList<>();
        PostgresGedAuditAnalyticsAdapter pgAnalytics = new PostgresGedAuditAnalyticsAdapter(auditRepository);
        GedAuditAnalyticsPort captureAnalytics = new GedAuditAnalyticsPort() {
            @Override public void recordAuditEvent(GedAnalyticsAuditEvent event) { pgAnalytics.recordAuditEvent(event); }
            @Override public void recordCourrierMetric(GedCourrierMetricEvent metric) { pgAnalytics.recordCourrierMetric(metric); }
            @Override public void recordStorageSnapshot(GedStorageSnapshotEvent snapshot) { emittedSnapshots.add(snapshot); }
            @Override public List<Map<String, Object>> queryRecentAuditEvents(String t, int l) { return pgAnalytics.queryRecentAuditEvents(t, l); }
            @Override public List<Map<String, Object>> queryCourrierSlaKpis(String u, int l) { return pgAnalytics.queryCourrierSlaKpis(u, l); }
        };

        GedChronoService chronoService = new GedChronoService(compteurRepository);
        GedAuditChainService auditChainService = new GedAuditChainService(auditRepository, captureAnalytics);
        GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);
        GedDossierService dossierService = new GedDossierService(dossierRepository, identityPort, auditChainService, props);
        GedDocumentCoreService coreService = new GedDocumentCoreService(
                documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository, aclRepository,
                dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                chronoService, aclEvaluator, auditChainService, props, new GedPdfWatermarkService()
        );
        GedAclService aclService = new GedAclService(aclRepository, documentRepository, dossierRepository, identityPort, auditChainService, props);

        PostgresGedSearchAdapter pgSearch = new PostgresGedSearchAdapter(
                documentRepository, versionRepository, aclRepository, dossierService, directoryPort);
        OpenSearchGedAdapter searchPort = new OpenSearchGedAdapter(props, pgSearch, new ObjectMapper());
        GedSearchService searchService = new GedSearchService(
                searchPort, documentRepository, versionRepository, aclRepository, dossierRepository,
                dossierService, aclEvaluator, directoryPort, identityPort, auditChainService, props
        );

        GedOcrEngine stubOcr = new GedOcrEngine() {
            @Override public String recognizeImage(byte[] imageBytes, String filename, String languages) {
                return "Marche SODEPA pastorale-adamaoua-2026 approuve";
            }
            @Override public boolean isAvailable() { return true; }
        };
        GedTextExtractorService textExtractor = new GedTextExtractorService(props, stubOcr);
        GedOcrProcessingService ocrService = new GedOcrProcessingService(
                documentRepository, versionRepository, storagePort, textExtractor,
                searchService, coreService, identityPort, auditChainService
        );

        GedActor admin = new GedActor(
                "11111111-1111-1111-1111-111111111111", "admin.ged", "Admin GED", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "MANAGE_GED_DOSSIERS", "MANAGE_GED_ACL", "PUBLISH_PUBLIC_GED", "ADMIN_GED_TYPES"),
                Set.of("POSTE_ADMIN"), Set.of("DAF"));
        GedActor readerDrh = new GedActor(
                "22222222-2222-2222-2222-222222222222", "agent.drh", "Agent DRH", "default",
                Set.of("VIEW_DOCUMENT_GED"), Set.of(), Set.of("DRH"));

        actorRef.set(admin);
        GedDossierEntity dafRoot = dossierService.createDossier(
                new CreateDossierCommand(null, "DAF_PG5", "Dossier DAF Lot 5", "DAF", ConfidentialityLevel.CONFIDENTIEL, true),
                "127.0.0.1");
        GedDossierEntity childFolder = dossierService.createDossier(
                new CreateDossierCommand(dafRoot.getId(), "ACCORDS_PG5", "Accords DAF Lot 5", "DAF", ConfidentialityLevel.CONFIDENTIEL, true),
                "127.0.0.1");

        // 1. Upload scan PDF sans texte + exécution OCR -> persistance colonnes Liquibase 59.0
        DocumentCreationResult confRes = coreService.creerDocument(
                new CreateDocumentCommand(
                        typeAccord.getId(), null, childFolder.getId(),
                        "Accord pastoral confidentiel", "Scan original", "DAF",
                        ConfidentialityLevel.CONFIDENTIEL, Map.of(), null, null, null, "v0.1"
                ),
                "accord-scan.pdf",
                new ByteArrayInputStream(createScannedPdf()),
                "127.0.0.1"
        );
        UUID confDocId = confRes.document().getId();
        UUID confVerId = confRes.versionInitiale().getId();
        ocrService.processVersionOcr(confDocId, confVerId);

        GedDocumentVersionEntity persistedVer = versionRepository.findById(confVerId).orElseThrow();
        assertThat(persistedVer.getStatutOcr()).isEqualTo("TERMINE");
        assertThat(persistedVer.getTexteExtrait()).contains("pastorale-adamaoua-2026");
        assertThat(persistedVer.getOcrErreur()).isNull();
        assertThat(persistedVer.getOcrTraiteLe()).isNotNull();

        // 2. Filtrage ACL PostgreSQL : invisible à DRH sans ACL, visible après ACL sur dossier racine + reindexFolderSubtree
        actorRef.set(readerDrh);
        assertThat(searchService.searchInternal("pastorale-adamaoua-2026", null, null, null, null, 0, 20).totalHits())
                .isZero();

        actorRef.set(admin);
        GedAclEntity folderAcl = aclService.upsertAcl(
                new GrantAclCommand(GedAclTargetType.DOSSIER, dafRoot.getId(), GedPrincipalType.USER, readerDrh.userId(), GedAclRight.READ, false, null),
                "127.0.0.1");
        assertThat(searchService.reindexFolderSubtree("default", dafRoot.getId())).isEqualTo(1);

        actorRef.set(readerDrh);
        SearchPageResult drhFound = searchService.searchInternal("pastorale-adamaoua-2026", null, null, null, null, 0, 20);
        assertThat(drhFound.provider()).isEqualTo("POSTGRES_FALLBACK");
        assertThat(drhFound.totalHits()).isEqualTo(1L);
        assertThat(drhFound.hits().get(0).highlightSnippet()).contains("<mark>pastorale-adamaoua-2026</mark>");

        // Révocation ACL + DENY -> disparition immédiate
        actorRef.set(admin);
        aclService.revokeAcl(folderAcl.getId(), "127.0.0.1");
        aclService.upsertAcl(
                new GrantAclCommand(GedAclTargetType.DOSSIER, childFolder.getId(), GedPrincipalType.USER, readerDrh.userId(), GedAclRight.READ, true, null),
                "127.0.0.1");
        searchService.reindexFolderSubtree("default", dafRoot.getId());

        actorRef.set(readerDrh);
        assertThat(searchService.searchInternal("pastorale-adamaoua-2026", null, null, null, null, 0, 20).totalHits())
                .isZero();

        // 3. Relance manuelle retriggerOcr + reindexTenant
        actorRef.set(admin);
        OcrVersionStatusResponse retriggered = ocrService.retriggerOcr(confDocId, confVerId, true, "127.0.0.1");
        assertThat(retriggered.statutOcr()).isEqualTo("TERMINE");

        // 4. Portail public fail-closed 404 puis recherche publique stricte PUBLIC_EXTERNE PDF/A
        ResponseStatusException closedEx = assertThrows(
                ResponseStatusException.class,
                () -> searchService.searchPublic("transhumance", null, 0, 20));
        assertThat(closedEx.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        DocumentCreationResult pubRes = coreService.creerDocument(
                new CreateDocumentCommand(
                        typeCom.getId(), null, null,
                        "Avis public de transhumance bovine 2026", "Communiqué officiel", "DAF",
                        ConfidentialityLevel.PUBLIC_EXTERNE, Map.of(), null, null, null, "PDF/A"
                ),
                "avis-transhumance.pdf",
                new ByteArrayInputStream(createNativePdf("Avis public SODEPA reglementant la transhumance bovine 2026.")),
                "127.0.0.1"
        );
        GedDocumentEntity pubDoc = documentRepository.findById(pubRes.document().getId()).orElseThrow();
        GedDocumentVersionEntity pubVer = versionRepository.findById(pubRes.versionInitiale().getId()).orElseThrow();
        pubDoc.setStatutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE);
        pubDoc.setDateFinDua(LocalDate.now().plusDays(20));
        documentRepository.save(pubDoc);
        pubVer.setEstPdfa(true);
        pubVer.setEstWormVerrouille(true);
        versionRepository.save(pubVer);

        coreService.publierExterne(pubDoc.getId(), "avis-transhumance-2026", "127.0.0.1");
        ocrService.processVersionOcr(pubDoc.getId(), pubVer.getId());

        props.getPublicPortal().setEnabled(true);
        PublicSearchPageResult pubSearch = searchService.searchPublic("transhumance", null, 0, 20);
        assertThat(pubSearch.totalHits()).isEqualTo(1L);
        assertThat(pubSearch.hits().get(0).publicSlug()).isEqualTo("avis-transhumance-2026");
        assertThat(searchService.searchPublic("pastorale-adamaoua-2026", null, 0, 20).totalHits()).isZero();

        // 5. Snapshots ClickHouse sur données réelles PostgreSQL
        GedStorageSnapshotScheduler scheduler = new GedStorageSnapshotScheduler(documentRepository, versionRepository, captureAnalytics);
        int snapshotsCount = scheduler.captureDailySnapshots(LocalDate.now());
        assertThat(snapshotsCount).isGreaterThanOrEqualTo(2);
        assertThat(emittedSnapshots).anySatisfy(s -> {
            assertThat(s.typeDocumentCode()).isEqualTo("COMMUNIQUE_PG_L5");
            assertThat(s.nbDocuments()).isGreaterThanOrEqualTo(1L);
            assertThat(s.tailleArchivesWormOctets()).isGreaterThan(0L);
            assertThat(s.nbOcrSucces()).isGreaterThanOrEqualTo(1L);
            assertThat(s.nbDuaEchue30j()).isGreaterThanOrEqualTo(1L);
        });
    }

    private static byte[] createNativePdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] createScannedPdf() throws Exception {
        BufferedImage img = new BufferedImage(100, 40, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 100; x++) {
            for (int y = 0; y < 40; y++) {
                img.setRGB(x, y, Color.WHITE.getRGB());
            }
        }
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            PDImageXObject pdImage = LosslessFactory.createFromImage(doc, img);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(pdImage, 40, 650, 100, 40);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
