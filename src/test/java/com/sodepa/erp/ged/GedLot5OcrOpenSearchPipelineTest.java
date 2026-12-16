package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.configuration.RabbitMqConfig;
import com.sodepa.erp.ged.adapters.sodepa.GedPipelineDispatchMessage;
import com.sodepa.erp.ged.adapters.sodepa.GedPipelineRabbitListener;
import com.sodepa.erp.ged.adapters.sodepa.GedPipelineRabbitPublisher;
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
import com.sodepa.erp.ged.core.application.GedTextExtractorService.ExtractionResult;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedFolderAclChangedEvent;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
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
import com.sodepa.erp.ged.core.presentation.rest.GedPublicSearchController;
import com.sodepa.erp.ged.core.presentation.rest.GedSearchController;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort.GedAnalyticsAuditEvent;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort.GedCourrierMetricEvent;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort.GedStorageSnapshotEvent;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchDocument;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchQuery;
import com.sodepa.erp.ged.core.spi.GedSearchIndexPort.GedSearchResultPage;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@DisplayName("GED Lot 5 — Extraction multi-formats, OCR, Pipeline RabbitMQ, OpenSearch ACL, Portail Public & Snapshots ClickHouse")
class GedLot5OcrOpenSearchPipelineTest {

    @Test
    @DisplayName("Extraction multi-formats : PDF natif, DOCX/XLSX/PPTX POI, texte brut et PDF scanné rasterisé vers OCR fra+eng")
    void textExtraction_nativePdf_officeFormats_text_and_scannedPdfWithOcrEngine() throws Exception {
        GedProperties props = new GedProperties();
        AtomicReference<String> capturedLanguages = new AtomicReference<>();
        AtomicReference<byte[]> capturedPng = new AtomicReference<>();
        GedOcrEngine stubEngine = new GedOcrEngine() {
            @Override
            public String recognizeImage(byte[] imageBytes, String filename, String languages) {
                capturedPng.set(imageBytes);
                capturedLanguages.set(languages);
                return "Accord cadre elevage bovin Faro 2026";
            }

            @Override
            public boolean isAvailable() {
                return true;
            }
        };

        GedTextExtractorService extractor = new GedTextExtractorService(props, stubEngine);

        // 1. PDF natif (>= 25 chars non blancs)
        byte[] nativePdf = createNativePdf("Note de service SODEPA relative a la campagne de vaccination bovine.");
        ExtractionResult nativeRes = extractor.extractText(nativePdf, "note.pdf", "application/pdf");
        assertThat(nativeRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(nativeRes.usedOcr()).isFalse();
        assertThat(nativeRes.text()).contains("vaccination bovine");

        // 2. Office DOCX / XLSX / PPTX via Apache POI 6
        ExtractionResult docxRes = extractor.extractText(
                createDocx("Directive generale abducteurs hydrauliques SODEPA"),
                "directive.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(docxRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(docxRes.usedOcr()).isFalse();
        assertThat(docxRes.text()).contains("abducteurs hydrauliques");

        ExtractionResult xlsxRes = extractor.extractText(
                createXlsx("Budget", "Fournitures ranch Ndokayo", "1450000"),
                "budget.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        assertThat(xlsxRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(xlsxRes.text()).contains("Fournitures ranch Ndokayo").contains("1450000");

        ExtractionResult pptxRes = extractor.extractText(
                createPptx("Plan strategique abattoir Yaounde 2026"),
                "presentation.pptx",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation");
        assertThat(pptxRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(pptxRes.text()).contains("abattoir Yaounde");

        // 3. Texte brut
        ExtractionResult txtRes = extractor.extractText(
                "Circulaire interne numerique archivee".getBytes(StandardCharsets.UTF_8),
                "circulaire.txt",
                "text/plain");
        assertThat(txtRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(txtRes.text()).contains("Circulaire interne");

        // 4. PDF scanné (image sans couche texte) -> rasterisation PDFRenderer + appel OCR fra+eng
        byte[] scannedPdf = createScannedImageOnlyPdf();
        ExtractionResult scannedRes = extractor.extractText(scannedPdf, "scan-contrat.pdf", "application/pdf");
        assertThat(scannedRes.statutOcr()).isEqualTo("TERMINE");
        assertThat(scannedRes.usedOcr()).isTrue();
        assertThat(scannedRes.text()).isEqualTo("Accord cadre elevage bovin Faro 2026");
        assertThat(capturedLanguages.get()).isEqualTo("fra+eng");
        assertThat(capturedPng.get()).isNotEmpty();
        assertThat(capturedPng.get()[0]).isEqualTo((byte) 0x89); // Signature PNG
    }

    @Test
    @DisplayName("Pipeline OCR, recherche plein texte ACL stricte, reprise après échec et cloisonnement PUBLIC_EXTERNE")
    void ocrProcessing_indexation_failureRecovery_and_aclAndPublicIsolation() throws Exception {
        AtomicBoolean failOcr = new AtomicBoolean(false);
        Fixture f = new Fixture(new GedOcrEngine() {
            @Override
            public String recognizeImage(byte[] imageBytes, String filename, String languages) {
                if (failOcr.get()) {
                    throw new IllegalStateException("Tika indisponible temporairement");
                }
                return "Clause confidentielle zebu-cameroon-2026 pour inspection sanitaire.";
            }

            @Override
            public boolean isAvailable() {
                return true;
            }
        });

        f.setActor(adminActor("admin-1", "ADMIN_DAF", "DAF"));
        GedTypeDocumentEntity typeNote = f.saveType("NOTE_SERVICE", "Note de service", ConfidentialityLevel.CONFIDENTIEL, 5);
        GedTypeDocumentEntity typePub = f.saveType("COMMUNIQUE_PUB", "Communiqué officiel", ConfidentialityLevel.PUBLIC_EXTERNE, 10);

        GedDossierEntity dafFolder = f.dossierService.createDossier(
                new CreateDossierCommand(null, "DAF", "Direction Financière", "DAF", ConfidentialityLevel.RESTREINT_UNITE, true),
                "127.0.0.1");
        GedDossierEntity confFolder = f.dossierService.createDossier(
                new CreateDossierCommand(dafFolder.getId(), "CONTRATS_DAF", "Contrats Confidentiels", "DAF", ConfidentialityLevel.CONFIDENTIEL, true),
                "127.0.0.1");

        // 1. Dépôt PDF scanné CONFIDENTIEL + exécution OCR -> événement RabbitMQ publié
        DocumentCreationResult confDocRes = f.coreService.creerDocument(
                new CreateDocumentCommand(
                        typeNote.getId(), null, confFolder.getId(),
                        "Convention sanitaire annuelle", "Scan annexe", "DAF",
                        ConfidentialityLevel.CONFIDENTIEL, Map.of(), null, null, null, "Scan initial"
                ),
                "scan-convention.pdf",
                new ByteArrayInputStream(createScannedImageOnlyPdf()),
                "127.0.0.1"
        );
        UUID confDocId = confDocRes.document().getId();
        UUID confVerId = confDocRes.versionInitiale().getId();
        assertThat(f.publishedEvents).anyMatch(e ->
                e instanceof GedDocumentIndexEvent evt && evt.documentId().equals(confDocId) && evt.runOcr());

        f.ocrProcessingService.processVersionOcr(confDocId, confVerId);
        GedDocumentVersionEntity processedVer = f.versions.get(confVerId);
        assertThat(processedVer.getStatutOcr()).isEqualTo("TERMINE");
        assertThat(processedVer.getTexteExtrait()).contains("zebu-cameroon-2026");
        assertThat(processedVer.getTexteExtraitRef()).contains("zebu-cameroon-2026");
        assertThat(processedVer.getOcrTraiteLe()).isNotNull();

        // Utilisateur sans ACL sur CONFIDENTIEL : 0 résultat même en cherchant le mot exact
        f.setActor(readerActor("user-drh", "DRH"));
        SearchPageResult unauthorizedRes = f.searchService.searchInternal("zebu-cameroon-2026", null, null, null, null, 0, 20);
        assertThat(unauthorizedRes.totalHits()).isZero();
        assertThat(unauthorizedRes.hits()).isEmpty();

        // Attribution ACL READ sur le dossier parent DAF + réindexation sous-arbre -> visible avec highlight & facettes
        f.setActor(adminActor("admin-1", "ADMIN_DAF", "DAF"));
        GedAclEntity grantedAcl = f.aclService.upsertAcl(
                new GrantAclCommand(GedAclTargetType.DOSSIER, dafFolder.getId(), GedPrincipalType.USER, "user-drh", GedAclRight.READ, false, null),
                "127.0.0.1");
        assertThat(f.publishedEvents).anyMatch(e ->
                e instanceof GedFolderAclChangedEvent evt && evt.dossierId().equals(dafFolder.getId()));

        int reindexed = f.searchService.reindexFolderSubtree("default", dafFolder.getId());
        assertThat(reindexed).isEqualTo(1);

        f.setActor(readerActor("user-drh", "DRH"));
        SearchPageResult authorizedRes = f.searchService.searchInternal("zebu-cameroon-2026", null, null, null, null, 0, 20);
        assertThat(authorizedRes.provider()).isEqualTo("POSTGRES_FALLBACK");
        assertThat(authorizedRes.totalHits()).isEqualTo(1L);
        assertThat(authorizedRes.hits().get(0).documentId()).isEqualTo(confDocId);
        assertThat(authorizedRes.hits().get(0).highlightSnippet()).contains("<mark>zebu-cameroon-2026</mark>");
        assertThat(authorizedRes.facets().byOcrStatus().get("TERMINE")).isEqualTo(1L);
        assertThat(authorizedRes.facets().byConfidentiality().get("CONFIDENTIEL")).isEqualTo(1L);

        // DENY explicite -> masquage immédiat
        f.setActor(adminActor("admin-1", "ADMIN_DAF", "DAF"));
        f.aclService.revokeAcl(grantedAcl.getId(), "127.0.0.1");
        f.aclService.upsertAcl(
                new GrantAclCommand(GedAclTargetType.DOSSIER, confFolder.getId(), GedPrincipalType.USER, "user-drh", GedAclRight.READ, true, null),
                "127.0.0.1");
        f.searchService.reindexFolderSubtree("default", dafFolder.getId());

        f.setActor(readerActor("user-drh", "DRH"));
        assertThat(f.searchService.searchInternal("zebu-cameroon-2026", null, null, null, null, 0, 20).totalHits()).isZero();

        // 2. Échec OCR puis relance synchrone
        f.setActor(adminActor("admin-1", "ADMIN_DAF", "DAF"));
        failOcr.set(true);
        DocumentCreationResult failDocRes = f.coreService.creerDocument(
                new CreateDocumentCommand(
                        typeNote.getId(), null, null,
                        "Annexe scannee illisible temporaire", "Meta reprise", "DAF",
                        ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null, "v0.1"
                ),
                "scan-retry.pdf",
                new ByteArrayInputStream(createScannedImageOnlyPdf()),
                "127.0.0.1"
        );
        UUID failDocId = failDocRes.document().getId();
        UUID failVerId = failDocRes.versionInitiale().getId();
        f.ocrProcessingService.processVersionOcr(failDocId, failVerId);

        assertThat(f.versions.get(failVerId).getStatutOcr()).isEqualTo("ECHEC");
        assertThat(f.versions.get(failVerId).getOcrErreur()).contains("Tika indisponible");
        // Document reste trouvable par son titre malgré l'échec OCR
        assertThat(f.searchService.searchInternal("illisible", null, null, null, "ECHEC", 0, 20).totalHits()).isEqualTo(1L);

        // Reprise après rétablissement du moteur OCR
        failOcr.set(false);
        OcrVersionStatusResponse retrigged = f.ocrProcessingService.retriggerOcr(failDocId, failVerId, true, "127.0.0.1");
        assertThat(retrigged.statutOcr()).isEqualTo("TERMINE");
        assertThat(retrigged.ocrErreur()).isNull();
        assertThat(f.searchService.searchInternal("zebu-cameroon-2026", null, null, ConfidentialityLevel.PUBLIC_INTERNE, "TERMINE", 0, 20).totalHits())
                .isEqualTo(1L);
        assertThat(f.searchService.searchInternal("zebu-cameroon-2026", null, null, null, "TERMINE", 0, 20).totalHits())
                .isEqualTo(2L);

        // 3. Recherche publique fail-closed puis PUBLIC_EXTERNE strict (PDF/A + VALIDE + publié)
        ResponseStatusException disabledEx = assertThrows(
                ResponseStatusException.class,
                () -> f.searchService.searchPublic("communique", null, 0, 20));
        assertThat(disabledEx.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        DocumentCreationResult pubDocRes = f.coreService.creerDocument(
                new CreateDocumentCommand(
                        typePub.getId(), null, null,
                        "Communique officiel campagne vaccinale 2026", "Diffusion externe", "DAF",
                        ConfidentialityLevel.PUBLIC_EXTERNE, Map.of(), null, null, null, "Version officielle"
                ),
                "communique-officiel.pdf",
                new ByteArrayInputStream(createNativePdf("Campagne officielle SODEPA vaccinale bovine ouverte sur tout le territoire.")),
                "127.0.0.1"
        );
        GedDocumentEntity pubDoc = f.docs.get(pubDocRes.document().getId());
        GedDocumentVersionEntity pubVer = f.versions.get(pubDocRes.versionInitiale().getId());
        pubDoc.setStatutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE);
        pubVer.setEstPdfa(true);
        f.coreService.publierExterne(pubDoc.getId(), "communique-vaccin-2026", "127.0.0.1");
        f.ocrProcessingService.processVersionOcr(pubDoc.getId(), pubVer.getId());

        f.props.getPublicPortal().setEnabled(true);
        PublicSearchPageResult pubResults = f.searchService.searchPublic("vaccinale", null, 0, 20);
        assertThat(pubResults.totalHits()).isEqualTo(1L);
        assertThat(pubResults.hits().get(0).publicSlug()).isEqualTo("communique-vaccin-2026");
        assertThat(pubResults.hits().get(0).highlightSnippet()).contains("<mark>vaccinale</mark>");

        // Aucun document CONFIDENTIEL ou BROUILLON ne doit fuiter sur le portail public
        PublicSearchPageResult secretOnPublic = f.searchService.searchPublic("zebu-cameroon-2026", null, 0, 20);
        assertThat(secretOnPublic.totalHits()).isZero();
    }

    @Test
    @DisplayName("Adaptateur OpenSearch RestClient : création mapping, indexation ACL, requête DSL bool/highlight & bascule 503 vers PostgreSQL")
    void openSearchAdapter_mockRestServiceServer_indexingDslHighlightAndFallback() throws Exception {
        GedProperties props = new GedProperties();
        props.getSearch().setProvider(GedProperties.SearchProvider.OPENSEARCH);
        props.getSearch().setOpensearchUrl("http://opensearch.local:9200");
        props.getSearch().setOpensearchIndex("sodepa-ged-documents");

        PostgresGedSearchAdapter fallback = mock(PostgresGedSearchAdapter.class);
        GedSearchResultPage fallbackPage = new GedSearchResultPage(List.of(), 0L, 0, 20);
        when(fallback.search(any())).thenReturn(fallbackPage);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ObjectMapper objectMapper = new ObjectMapper();
        OpenSearchGedAdapter adapter = new OpenSearchGedAdapter(props, fallback, objectMapper, builder.build());

        UUID docId = UUID.randomUUID();
        GedSearchDocument doc = new GedSearchDocument(
                docId, "default", "NS-2026-DAF-0001", "Directive sécurité alimentaire",
                "NOTE_SERVICE", DocumentLifecycleStatus.VALIDE_PUBLIE, ConfidentialityLevel.RESTREINT_UNITE,
                "DAF", "u-1", "Contrôle vétérinaire et abattage bovin SODEPA.",
                Map.of("exercice", "2026"),
                Set.of("UNIT:DAF", "USER:u-1"), Set.of("USER:u-denied"), false, Instant.now()
        );

        server.expect(requestTo("http://opensearch.local:9200/sodepa-ged-documents"))
                .andExpect(method(HttpMethod.HEAD))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo("http://opensearch.local:9200/sodepa-ged-documents"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("allowedPrincipals")))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://opensearch.local:9200/sodepa-ged-documents/_doc/" + docId + "?refresh=wait_for"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().string(containsString("\"allowedPrincipals\"")))
                .andExpect(content().string(containsString("\"deniedPrincipals\"")))
                .andExpect(content().string(containsString("\"publiclyExposed\":false")))
                .andRespond(withSuccess("{\"result\":\"created\"}", MediaType.APPLICATION_JSON));

        String osResponse = """
                {
                  "hits": {
                    "total": { "value": 1 },
                    "hits": [
                      {
                        "_score": 7.42,
                        "_source": {
                          "documentId": "%s",
                          "numeroChrono": "NS-2026-DAF-0001",
                          "titre": "Directive sécurité alimentaire",
                          "typeDocumentCode": "NOTE_SERVICE",
                          "niveauConfidentialite": "RESTREINT_UNITE"
                        },
                        "highlight": {
                          "texteOcr": ["Contrôle <mark>vétérinaire</mark> et abattage bovin SODEPA."]
                        }
                      }
                    ]
                  }
                }
                """.formatted(docId);

        server.expect(requestTo("http://opensearch.local:9200/sodepa-ged-documents/_search"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(req -> {
                    JsonNode dsl = objectMapper.readTree(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) req).getBodyAsBytes());
                    assertThat(dsl.path("query").path("bool").path("filter").toString()).contains("allowedPrincipals");
                    assertThat(dsl.path("query").path("bool").path("must_not").toString()).contains("deniedPrincipals");
                    assertThat(dsl.path("highlight").path("pre_tags").toString()).contains("<mark>");
                })
                .andRespond(withSuccess(osResponse, MediaType.APPLICATION_JSON));

        // 2e requête en erreur 503 -> bascule transparente PostgreSQL
        server.expect(requestTo("http://opensearch.local:9200/sodepa-ged-documents/_search"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        adapter.indexDocument(doc);
        GedSearchQuery query = new GedSearchQuery(
                "default", "vétérinaire", null, null, null, Set.of("UNIT:DAF"), false, 0, 20);
        GedSearchResultPage page = adapter.search(query);
        assertThat(page.totalHits()).isEqualTo(1L);
        assertThat(page.hits().get(0).documentId()).isEqualTo(docId);
        assertThat(page.hits().get(0).score()).isEqualTo(7.42);
        assertThat(page.hits().get(0).highlightSnippet()).contains("<mark>vétérinaire</mark>");

        GedSearchResultPage fallbackResult = adapter.search(query);
        assertThat(fallbackResult).isSameAs(fallbackPage);
        verify(fallback).search(query);
        server.verify();
    }

    @Test
    @DisplayName("RabbitMQ Pipeline Publisher/Listener : routage OCR vs Index, ACL dossier, suppression & résilience AmqpException")
    void rabbitPipeline_publisherAfterCommit_and_listenerRouting() {
        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        GedPipelineRabbitPublisher publisher = new GedPipelineRabbitPublisher(rabbitTemplate);

        UUID docId = UUID.randomUUID();
        UUID verId = UUID.randomUUID();
        UUID dossierId = UUID.randomUUID();

        publisher.onDocumentEvent(new GedDocumentIndexEvent(docId, verId, "default", true, false));
        verify(rabbitTemplate).convertAndSend(
                RabbitMqConfig.GED_PIPELINE_EXCHANGE,
                RabbitMqConfig.ROUTING_GED_OCR,
                new GedPipelineDispatchMessage(docId, verId, "default", null, true, false, false));

        publisher.onDocumentEvent(new GedDocumentIndexEvent(docId, verId, "default", false, false));
        verify(rabbitTemplate).convertAndSend(
                RabbitMqConfig.GED_PIPELINE_EXCHANGE,
                RabbitMqConfig.ROUTING_GED_INDEX,
                new GedPipelineDispatchMessage(docId, verId, "default", null, false, false, false));

        publisher.onFolderAclChanged(new GedFolderAclChangedEvent(dossierId, "default"));
        verify(rabbitTemplate).convertAndSend(
                RabbitMqConfig.GED_PIPELINE_EXCHANGE,
                RabbitMqConfig.ROUTING_GED_INDEX,
                new GedPipelineDispatchMessage(null, null, "default", dossierId, false, false, true));

        // Tolérance à une panne RabbitMQ : journalise sans jeter d'exception
        doThrow(new AmqpConnectException(new RuntimeException("Broker down")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));
        publisher.onDocumentEvent(new GedDocumentIndexEvent(docId, verId, "default", true, false));

        GedOcrProcessingService ocrMock = mock(GedOcrProcessingService.class);
        GedSearchService searchMock = mock(GedSearchService.class);
        GedPipelineRabbitListener listener = new GedPipelineRabbitListener(ocrMock, searchMock);

        listener.consumeOcrTask(new GedPipelineDispatchMessage(docId, verId, "default", null, true, false, false));
        verify(ocrMock).processVersionOcr(docId, verId);

        listener.consumeIndexTask(new GedPipelineDispatchMessage(null, null, "default", dossierId, false, false, true));
        verify(searchMock).reindexFolderSubtree("default", dossierId);

        listener.consumeIndexTask(new GedPipelineDispatchMessage(docId, null, "default", null, false, true, false));
        verify(searchMock).deleteDocumentFromIndex(docId);

        listener.consumeIndexTask(new GedPipelineDispatchMessage(docId, null, "default", null, false, false, false));
        verify(searchMock).indexDocumentById(docId);
    }

    @Test
    @DisplayName("Scheduler Snapshots ClickHouse : agrégation exacte volumétrie travail/WORM, taux OCR et échéances DUA")
    void storageSnapshotScheduler_emitsExactCountsAndMetrics() {
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        List<GedStorageSnapshotEvent> emitted = new ArrayList<>();
        GedAuditAnalyticsPort analyticsPort = new GedAuditAnalyticsPort() {
            @Override public void recordAuditEvent(GedAnalyticsAuditEvent event) {}
            @Override public void recordCourrierMetric(GedCourrierMetricEvent metric) {}
            @Override public void recordStorageSnapshot(GedStorageSnapshotEvent snapshot) { emitted.add(snapshot); }
            @Override public List<Map<String, Object>> queryRecentAuditEvents(String t, int l) { return List.of(); }
            @Override public List<Map<String, Object>> queryCourrierSlaKpis(String u, int l) { return List.of(); }
        };

        GedTypeDocumentEntity typeNote = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID()).code("NOTE_SERVICE").libelle("Note").famille("ADM")
                .patternChrono("NS").confidentialiteDefaut(ConfidentialityLevel.RESTREINT_UNITE)
                .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE).creeLe(Instant.now()).build();

        LocalDate today = LocalDate.of(2026, 6, 15);
        GedDocumentEntity doc1 = GedDocumentEntity.builder()
                .id(UUID.randomUUID()).tenantId("default").numeroChrono("NS-1").titre("D1")
                .typeDocument(typeNote).statutCycleVie(DocumentLifecycleStatus.ARCHIVE_PROBANT)
                .niveauConfidentialite(ConfidentialityLevel.RESTREINT_UNITE)
                .dateFinDua(today.plusDays(15)).uniteEmettriceCode("DAF").auteurId("u1").creeLe(Instant.now()).build();
        GedDocumentEntity doc2 = GedDocumentEntity.builder()
                .id(UUID.randomUUID()).tenantId("default").numeroChrono("NS-2").titre("D2")
                .typeDocument(typeNote).statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.RESTREINT_UNITE)
                .dateFinDua(today.plusDays(120)).uniteEmettriceCode("DAF").auteurId("u1").creeLe(Instant.now()).build();

        GedDocumentVersionEntity v1 = GedDocumentVersionEntity.builder()
                .id(UUID.randomUUID()).document(doc1).numeroMajeur(1).numeroMineur(0).numeroAffiche("v1.0")
                .bucketS3("worm").s3ObjectKey("k1").nomFichier("d1.pdf").mimeType("application/pdf")
                .tailleOctets(12_000L).sha256Hash("a".repeat(64)).estWormVerrouille(true)
                .statutOcr("TERMINE").auteurId("u1").creeLe(Instant.now()).build();
        GedDocumentVersionEntity v2 = GedDocumentVersionEntity.builder()
                .id(UUID.randomUUID()).document(doc2).numeroMajeur(0).numeroMineur(1).numeroAffiche("v0.1")
                .bucketS3("work").s3ObjectKey("k2").nomFichier("d2.pdf").mimeType("application/pdf")
                .tailleOctets(4_500L).sha256Hash("b".repeat(64)).estWormVerrouille(false)
                .statutOcr("ECHEC").auteurId("u1").creeLe(Instant.now()).build();

        when(docRepo.findAll()).thenReturn(List.of(doc1, doc2));
        when(verRepo.findAll()).thenReturn(List.of(v1, v2));

        GedStorageSnapshotScheduler scheduler = new GedStorageSnapshotScheduler(docRepo, verRepo, analyticsPort);
        int count = scheduler.captureDailySnapshots(today);

        assertThat(count).isEqualTo(1);
        assertThat(emitted).hasSize(1);
        GedStorageSnapshotEvent snap = emitted.get(0);
        assertThat(snap.typeDocumentCode()).isEqualTo("NOTE_SERVICE");
        assertThat(snap.niveauConfidentialite()).isEqualTo(ConfidentialityLevel.RESTREINT_UNITE);
        assertThat(snap.nbDocuments()).isEqualTo(2L);
        assertThat(snap.nbVersions()).isEqualTo(2L);
        assertThat(snap.tailleTravailOctets()).isEqualTo(4_500L);
        assertThat(snap.tailleArchivesWormOctets()).isEqualTo(12_000L);
        assertThat(snap.nbOcrSucces()).isEqualTo(1L);
        assertThat(snap.nbOcrEchec()).isEqualTo(1L);
        assertThat(snap.nbDuaEchue30j()).isEqualTo(1L);
        assertThat(snap.nbDuaEchue90j()).isEqualTo(1L);
        assertThat(snap.nbDuaEchue365j()).isEqualTo(2L);
    }

    @Test
    @DisplayName("Contrôleurs REST Recherche & OCR : délégation des endpoints internes et publics")
    void controllers_internalAndPublicSearch_delegateProperly() {
        GedSearchService searchSvc = mock(GedSearchService.class);
        GedOcrProcessingService ocrSvc = mock(GedOcrProcessingService.class);
        GedStorageSnapshotScheduler snapSvc = mock(GedStorageSnapshotScheduler.class);

        UUID docId = UUID.randomUUID();
        UUID verId = UUID.randomUUID();
        SearchPageResult expectedPage = new SearchPageResult("OPENSEARCH", List.of(), 0L, 0, 20,
                new GedSearchService.SearchFacets(Map.of(), Map.of(), Map.of(), Map.of()));
        OcrVersionStatusResponse expectedOcr = new OcrVersionStatusResponse(
                verId, "v0.1", "doc.pdf", "TERMINE", "extrait", null, Instant.now());
        PublicSearchPageResult expectedPub = new PublicSearchPageResult(List.of(), 0L, 0, 20);

        when(searchSvc.searchInternal("sodepa", "NOTE_SERVICE", DocumentLifecycleStatus.VALIDE_PUBLIE, null, "TERMINE", 0, 20))
                .thenReturn(expectedPage);
        when(ocrSvc.getDocumentOcrStatus(docId, "10.0.0.5")).thenReturn(List.of(expectedOcr));
        when(ocrSvc.retriggerOcr(docId, verId, true, "10.0.0.5")).thenReturn(expectedOcr);
        when(searchSvc.reindexTenant("10.0.0.5")).thenReturn(14);
        when(snapSvc.captureDailySnapshots(LocalDate.of(2026, 6, 15))).thenReturn(3);
        when(searchSvc.searchPublic("sodepa", null, 0, 20)).thenReturn(expectedPub);

        GedSearchController controller = new GedSearchController(searchSvc, ocrSvc, snapSvc);
        GedPublicSearchController publicController = new GedPublicSearchController(searchSvc);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.0.0.5");

        assertThat(controller.search("sodepa", "NOTE_SERVICE", DocumentLifecycleStatus.VALIDE_PUBLIE, null, "TERMINE", 0, 20).getBody())
                .isSameAs(expectedPage);
        assertThat(controller.getOcrStatus(docId, req).getBody()).containsExactly(expectedOcr);
        assertThat(controller.retriggerOcr(docId, verId, true, req).getBody()).isEqualTo(expectedOcr);
        assertThat(controller.reindexTenant(req).getBody()).containsEntry("indexedCount", 14);
        assertThat(controller.runSnapshots(LocalDate.of(2026, 6, 15)).getBody()).containsEntry("snapshotsEmitted", 3);

        var pubResp = publicController.searchPublic("sodepa", null, 0, 20);
        assertThat(pubResp.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(pubResp.getBody()).isSameAs(expectedPub);
    }

    private static GedActor adminActor(String id, String permissionExtra, String unit) {
        return new GedActor(
                id, "admin.ged", "Admin GED", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "MANAGE_GED_DOSSIERS", "MANAGE_GED_ACL", "PUBLISH_PUBLIC_GED", "ADMIN_GED_TYPES", permissionExtra),
                Set.of("POSTE_ADMIN"), Set.of(unit)
        );
    }

    private static GedActor readerActor(String id, String unit) {
        return new GedActor(
                id, id, id, "default",
                Set.of("VIEW_DOCUMENT_GED"),
                Set.of(), Set.of(unit)
        );
    }

    private static byte[] createNativePdf(String line) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 11);
                cs.newLineAtOffset(50, 700);
                cs.showText(line);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] createScannedImageOnlyPdf() throws Exception {
        BufferedImage img = new BufferedImage(120, 40, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 120; x++) {
            for (int y = 0; y < 40; y++) {
                img.setRGB(x, y, Color.WHITE.getRGB());
            }
        }
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            PDImageXObject pdImage = LosslessFactory.createFromImage(doc, img);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(pdImage, 50, 650, 120, 40);
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static byte[] createDocx(String text) throws Exception {
        try (XWPFDocument docx = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            docx.createParagraph().createRun().setText(text);
            docx.write(out);
            return out.toByteArray();
        }
    }

    private static byte[] createXlsx(String sheetName, String colA, String colB) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            var sheet = wb.createSheet(sheetName);
            var row = sheet.createRow(0);
            row.createCell(0).setCellValue(colA);
            row.createCell(1).setCellValue(colB);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static byte[] createPptx(String slideText) throws Exception {
        try (XMLSlideShow ppt = new XMLSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSLFSlide slide = ppt.createSlide();
            XSLFTextBox box = slide.createTextBox();
            box.setText(slideText);
            ppt.write(out);
            return out.toByteArray();
        }
    }

    private static final class Fixture {
        final GedProperties props = new GedProperties();
        final Map<UUID, GedTypeDocumentEntity> types = new LinkedHashMap<>();
        final Map<UUID, GedDossierEntity> dossiers = new LinkedHashMap<>();
        final Map<UUID, GedDocumentEntity> docs = new LinkedHashMap<>();
        final Map<UUID, GedDocumentVersionEntity> versions = new LinkedHashMap<>();
        final Map<UUID, GedDocumentLienEntity> liens = new LinkedHashMap<>();
        final Map<UUID, GedAclEntity> acls = new LinkedHashMap<>();
        final Map<String, GedChronoCompteurEntity> compteurs = new LinkedHashMap<>();
        final List<GedAuditEvenementEntity> audits = new ArrayList<>();
        final Map<String, byte[]> binaryMap = new LinkedHashMap<>();
        final List<Object> publishedEvents = new ArrayList<>();

        final AtomicReference<GedActor> currentActor = new AtomicReference<>();
        final GedDirectoryPort directoryPort;
        final GedIdentityPort identityPort;
        final GedDossierService dossierService;
        final GedDocumentCoreService coreService;
        final GedAclService aclService;
        final GedSearchService searchService;
        final GedOcrProcessingService ocrProcessingService;

        Fixture(GedOcrEngine ocrEngine) {
            ApplicationEventPublisher eventPublisher = publishedEvents::add;

            this.identityPort = new GedIdentityPort() {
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

            this.directoryPort = mock(GedDirectoryPort.class);
            when(directoryPort.findAncestorUnitCodes(anyString())).thenReturn(List.of());

            GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
                @Override
                public GedStoredObject storeWorkingVersion(String b, String k, InputStream in, long l, String ct) {
                    try {
                        byte[] bytes = in.readAllBytes();
                        binaryMap.put(b + "|" + k, bytes);
                        String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                        return new GedStoredObject(b, k, "v1", sha, bytes.length, false);
                    } catch (Exception ex) {
                        throw new IllegalStateException(ex);
                    }
                }
                @Override public GedStoredObject archiveWithWormLock(String b, String k, InputStream in, long l, String ct, LocalDate r) {
                    return storeWorkingVersion(b, k, in, l, ct);
                }
                @Override public InputStream openStream(String b, String k, String v) {
                    return new ByteArrayInputStream(binaryMap.getOrDefault(b + "|" + k, new byte[0]));
                }
                @Override public void setLegalHold(String b, String k, String v, boolean e) {}
                @Override public void deleteObjectIfUnlocked(String b, String k, String v) {}
            };

            GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
            when(typeRepo.save(any())).thenAnswer(inv -> {
                GedTypeDocumentEntity e = inv.getArgument(0);
                types.put(e.getId(), e);
                return e;
            });
            when(typeRepo.findByCodeIgnoreCase(anyString())).thenAnswer(inv -> {
                String c = inv.getArgument(0);
                return types.values().stream().filter(t -> t.getCode().equalsIgnoreCase(c)).findFirst();
            });
            when(typeRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(types.get(inv.<UUID>getArgument(0))));

            GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
            when(dossierRepo.save(any())).thenAnswer(inv -> {
                GedDossierEntity d = inv.getArgument(0);
                dossiers.put(d.getId(), d);
                return d;
            });
            when(dossierRepo.findByTenantIdAndCodeIgnoreCase(anyString(), anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0), c = inv.getArgument(1);
                return dossiers.values().stream()
                        .filter(d -> d.getTenantId().equals(t) && d.getCode().equalsIgnoreCase(c)).findFirst();
            });
            when(dossierRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(dossiers.get(id)).filter(d -> d.getTenantId().equals(t));
            });
            when(dossierRepo.findByTenantIdAndMaterializedPathStartingWithOrderByMaterializedPathAsc(anyString(), anyString()))
                    .thenAnswer(inv -> {
                        String t = inv.getArgument(0), prefix = inv.getArgument(1);
                        return dossiers.values().stream()
                                .filter(d -> d.getTenantId().equals(t) && d.getMaterializedPath().startsWith(prefix))
                                .sorted(Comparator.comparing(GedDossierEntity::getMaterializedPath))
                                .toList();
                    });

            GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
            when(docRepo.save(any())).thenAnswer(inv -> {
                GedDocumentEntity d = inv.getArgument(0);
                docs.put(d.getId(), d);
                return d;
            });
            when(docRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(docs.get(inv.<UUID>getArgument(0))));
            when(docRepo.findByTenantIdAndId(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                UUID id = inv.getArgument(1);
                return Optional.ofNullable(docs.get(id)).filter(d -> d.getTenantId().equals(t));
            });
            when(docRepo.findByTenantId(anyString())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                return docs.values().stream().filter(d -> d.getTenantId().equals(t)).toList();
            });
            when(docRepo.findByTenantIdAndDossierIdIn(anyString(), any())).thenAnswer(inv -> {
                String t = inv.getArgument(0);
                Collection<UUID> ids = inv.getArgument(1);
                return docs.values().stream()
                        .filter(d -> d.getTenantId().equals(t) && d.getDossier() != null && ids.contains(d.getDossier().getId()))
                        .toList();
            });

            GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
            when(verRepo.save(any())).thenAnswer(inv -> {
                GedDocumentVersionEntity v = inv.getArgument(0);
                versions.put(v.getId(), v);
                return v;
            });
            when(verRepo.findByDocumentIdAndId(any(), any())).thenAnswer(inv -> {
                UUID did = inv.getArgument(0), vid = inv.getArgument(1);
                return Optional.ofNullable(versions.get(vid)).filter(v -> v.getDocument().getId().equals(did));
            });
            when(verRepo.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(any())).thenAnswer(inv -> {
                UUID did = inv.getArgument(0);
                return versions.values().stream().filter(v -> v.getDocument().getId().equals(did)).toList();
            });
            when(verRepo.findBySha256Hash(anyString())).thenReturn(List.of());

            GedDocumentLienRepository lienRepo = mock(GedDocumentLienRepository.class);
            when(lienRepo.save(any())).thenAnswer(inv -> {
                GedDocumentLienEntity l = inv.getArgument(0);
                liens.put(l.getId(), l);
                return l;
            });

            GedAclRepository aclRepo = mock(GedAclRepository.class);
            when(aclRepo.save(any())).thenAnswer(inv -> {
                GedAclEntity a = inv.getArgument(0);
                acls.put(a.getId(), a);
                return a;
            });
            when(aclRepo.findById(any())).thenAnswer(inv -> Optional.ofNullable(acls.get(inv.<UUID>getArgument(0))));
            org.mockito.Mockito.doAnswer(inv -> {
                GedAclEntity a = inv.getArgument(0);
                acls.remove(a.getId());
                return null;
            }).when(aclRepo).delete(any());
            when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenAnswer(inv -> {
                GedAclTargetType tt = inv.getArgument(0);
                UUID cid = inv.getArgument(1);
                return new ArrayList<>(acls.values().stream()
                        .filter(a -> a.getCibleType() == tt && a.getCibleId().equals(cid)).toList());
            });
            when(aclRepo.findByCibleTypeAndCibleIdIn(any(), any())).thenAnswer(inv -> {
                GedAclTargetType tt = inv.getArgument(0);
                Collection<UUID> ids = inv.getArgument(1);
                return new ArrayList<>(acls.values().stream()
                        .filter(a -> a.getCibleType() == tt && ids.contains(a.getCibleId())).toList());
            });

            GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
            when(compteurRepo.findForUpdate(anyString(), any(), anyInt(), anyString())).thenAnswer(inv -> {
                String key = inv.getArgument(0) + "|" + inv.getArgument(1) + "|" + inv.getArgument(2) + "|" + inv.getArgument(3);
                return Optional.ofNullable(compteurs.get(key));
            });
            when(compteurRepo.save(any())).thenAnswer(inv -> {
                GedChronoCompteurEntity e = inv.getArgument(0);
                String key = e.getTenantId() + "|" + e.getTypeDocument().getId() + "|" + e.getAnnee() + "|" + e.getUniteCode();
                compteurs.put(key, e);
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

            GedAuditAnalyticsPort analyticsPort = mock(GedAuditAnalyticsPort.class);
            GedChronoService chronoService = new GedChronoService(compteurRepo);
            GedAuditChainService auditChainService = new GedAuditChainService(auditRepo, analyticsPort);
            GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);

            this.dossierService = new GedDossierService(dossierRepo, identityPort, auditChainService, props);
            this.coreService = new GedDocumentCoreService(
                    docRepo, verRepo, lienRepo, typeRepo, dossierRepo, aclRepo,
                    dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                    chronoService, aclEvaluator, auditChainService, props, new GedPdfWatermarkService(), eventPublisher
            );
            this.aclService = new GedAclService(docRepo != null ? aclRepo : null, docRepo, dossierRepo, identityPort, auditChainService, props, eventPublisher);

            PostgresGedSearchAdapter pgSearch = new PostgresGedSearchAdapter(docRepo, verRepo, aclRepo, dossierService, directoryPort);
            OpenSearchGedAdapter osSearch = new OpenSearchGedAdapter(props, pgSearch, new ObjectMapper());
            this.searchService = new GedSearchService(
                    osSearch, docRepo, verRepo, aclRepo, dossierRepo,
                    dossierService, aclEvaluator, directoryPort, identityPort, auditChainService, props
            );
            GedTextExtractorService extractor = new GedTextExtractorService(props, ocrEngine);
            this.ocrProcessingService = new GedOcrProcessingService(
                    docRepo, verRepo, storagePort, extractor, searchService,
                    coreService, identityPort, auditChainService, eventPublisher
            );
        }

        void setActor(GedActor actor) {
            currentActor.set(actor);
        }

        GedTypeDocumentEntity saveType(String code, String libelle, ConfidentialityLevel level, int duaYears) {
            GedTypeDocumentEntity t = GedTypeDocumentEntity.builder()
                    .id(UUID.randomUUID())
                    .code(code)
                    .libelle(libelle)
                    .famille("ADMINISTRATIF")
                    .patternChrono("{TYPE}-{AAAA}-{UNITE}-{SEQ:05d}")
                    .confidentialiteDefaut(level)
                    .duaAnnees(duaYears)
                    .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                    .creeLe(Instant.now())
                    .build();
            types.put(t.getId(), t);
            return t;
        }
    }
}
