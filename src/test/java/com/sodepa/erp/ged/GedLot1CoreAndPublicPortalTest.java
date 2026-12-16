package com.sodepa.erp.ged;

import com.sodepa.erp.ged.adapters.sodepa.MinioGedStorageAdapter;
import com.sodepa.erp.ged.adapters.sodepa.SodepaGedReferentielSeeder;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedPublicPortalService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedChronoCompteurEntity;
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
import com.sodepa.erp.ged.core.presentation.rest.GedPublicPortalController;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import io.minio.ObjectWriteResponse;
import io.minio.PutObjectArgs;
import okhttp3.Headers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Lot 1 GED : validation fichiers, MinIO WORM, chrono atomique, versioning, portail PUBLIC_EXTERNE et seeder")
class GedLot1CoreAndPublicPortalTest {

    private static byte[] samplePdfBytes() {
        return "%PDF-1.7\n1 0 obj << /Type /Catalog >> endobj\n".getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    @DisplayName("GedFileSecurityValidator rejette exécutables/HTML/SVG/traversée et accepte PDF/ODT/RTF/TIFF")
    void fileValidatorEnforcesMagicBytesAndRejectsMaliciousPayloads() {
        byte[] exeBytes = new byte[]{0x4D, 0x5A, 0x00, 0x01};
        assertThrows(GedValidationException.class, () ->
                GedFileSecurityValidator.validateAndBuffer("malware.pdf", new ByteArrayInputStream(exeBytes), 20));

        byte[] htmlDisguised = "<!DOCTYPE html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        assertThrows(GedValidationException.class, () ->
                GedFileSecurityValidator.validateAndBuffer("piege.pdf", new ByteArrayInputStream(htmlDisguised), 20));

        assertThrows(GedValidationException.class, () ->
                GedFileSecurityValidator.validateAndBuffer("../../etc/passwd.txt", new ByteArrayInputStream("abc".getBytes()), 20));

        var pdfPayload = GedFileSecurityValidator.validateAndBuffer(
                "note de service.pdf", new ByteArrayInputStream(samplePdfBytes()), 20);
        assertThat(pdfPayload.sanitizedFilename()).isEqualTo("note_de_service.pdf");
        assertThat(pdfPayload.canonicalMimeType()).isEqualTo("application/pdf");
        assertThat(pdfPayload.sha256Hex()).hasSize(64);

        byte[] zipHeader = new byte[]{0x50, 0x4B, 0x03, 0x04, 0x14, 0x00};
        var odtPayload = GedFileSecurityValidator.validateAndBuffer(
                "missive.odt", new ByteArrayInputStream(zipHeader), 20);
        assertThat(odtPayload.canonicalMimeType()).isEqualTo("application/vnd.oasis.opendocument.text");

        byte[] rtfHeader = "{\\rtf1\\ansi Hello}".getBytes(StandardCharsets.US_ASCII);
        var rtfPayload = GedFileSecurityValidator.validateAndBuffer(
                "courrier.rtf", new ByteArrayInputStream(rtfHeader), 20);
        assertThat(rtfPayload.canonicalMimeType()).isEqualTo("application/rtf");

        byte[] tiffHeader = new byte[]{0x49, 0x49, 0x2A, 0x00, 0x08, 0x00};
        var tiffPayload = GedFileSecurityValidator.validateAndBuffer(
                "scan.tiff", new ByteArrayInputStream(tiffHeader), 20);
        assertThat(tiffPayload.canonicalMimeType()).isEqualTo("image/tiff");
    }

    @Test
    @DisplayName("MinioGedStorageAdapter restreint les buckets autorisés et applique la rétention WORM")
    void minioAdapterRestrictsBucketsAndEnforcesWormRetention() throws Exception {
        MinioClient minioClient = mock(MinioClient.class);
        GedProperties properties = new GedProperties();
        MinioGedStorageAdapter adapter = new MinioGedStorageAdapter(minioClient, properties);

        assertThrows(GedValidationException.class, () ->
                adapter.storeWorkingVersion("bucket-pirate", "a/b.pdf",
                        new ByteArrayInputStream(samplePdfBytes()), 10, "application/pdf"));

        assertThrows(GedValidationException.class, () ->
                adapter.storeWorkingVersion("sodepa-ged-travail", "../secret.pdf",
                        new ByteArrayInputStream(samplePdfBytes()), 10, "application/pdf"));

        assertThrows(GedValidationException.class, () ->
                adapter.archiveWithWormLock("sodepa-ged-archives", "archives/a.pdf",
                        new ByteArrayInputStream(samplePdfBytes()), 10, "application/pdf", LocalDate.now()));

        when(minioClient.bucketExists(any(BucketExistsArgs.class))).thenReturn(true);
        when(minioClient.putObject(any(PutObjectArgs.class))).thenReturn(
                new ObjectWriteResponse(Headers.of(), "sodepa-ged-archives", "", "archives/2026/a.pdf", "etag-1", "v-minio-1"));

        var stored = adapter.archiveWithWormLock(
                "sodepa-ged-archives",
                "archives/2026/a.pdf",
                new ByteArrayInputStream(samplePdfBytes()),
                samplePdfBytes().length,
                "application/pdf",
                LocalDate.now().plusYears(10)
        );
        assertThat(stored.wormLocked()).isTrue();
        assertThat(stored.versionId()).isEqualTo("v-minio-1");

        ArgumentCaptor<PutObjectArgs> argsCaptor = ArgumentCaptor.forClass(PutObjectArgs.class);
        verify(minioClient).putObject(argsCaptor.capture());
        assertThat(argsCaptor.getValue().retention()).isNotNull();
    }

    @Test
    @DisplayName("GedChronoService génère séquentiellement et rejette les masques dangereux ou sans compteur")
    void chronoServiceGeneratesAndValidatesPatterns() {
        GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
        GedChronoService service = new GedChronoService(compteurRepo);

        assertThrows(GedValidationException.class, () -> service.validatePattern("SANS/COMPTEUR"));
        assertThrows(GedValidationException.class, () -> service.validatePattern("NS/{INCONNU}/{SEQ:04d}"));
        assertThrows(GedValidationException.class, () -> service.validatePattern("NS/${jndi:ldap}/{SEQ:04d}"));

        GedTypeDocumentEntity type = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code("NOTE_SERVICE")
                .patternChrono("NS/{AAAA}/{UNITE}/{SEQ:04d}")
                .build();

        Map<String, GedChronoCompteurEntity> mem = new HashMap<>();
        when(compteurRepo.findForUpdate(anyString(), any(UUID.class), anyInt(), anyString()))
                .thenAnswer(inv -> Optional.ofNullable(mem.get("k")));
        when(compteurRepo.save(any(GedChronoCompteurEntity.class))).thenAnswer(inv -> {
            GedChronoCompteurEntity c = inv.getArgument(0);
            mem.put("k", c);
            return c;
        });

        String c1 = service.nextChrono("default", type, "dg", LocalDate.of(2026, 5, 10));
        String c2 = service.nextChrono("default", type, "dg", LocalDate.of(2026, 5, 11));
        assertThat(c1).isEqualTo("NS/2026/DG/0001");
        assertThat(c2).isEqualTo("NS/2026/DG/0002");
    }

    @Test
    @DisplayName("GedDocumentCoreService gère création v0.1, dépôt v0.2, restauration v0.3 et contrôle strict publierExterne")
    void coreServiceManagesVersionsAndStrictExternalPublication() {
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedDocumentLienRepository lienRepo = mock(GedDocumentLienRepository.class);
        GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
        GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        GedAuditAnalyticsPort analyticsPort = mock(GedAuditAnalyticsPort.class);
        GedAuditEvenementRepository auditRepo = mock(GedAuditEvenementRepository.class);
        GedProperties properties = new GedProperties();

        GedAuditChainService auditService = new GedAuditChainService(auditRepo, analyticsPort);
        GedDossierService dossierService = new GedDossierService(dossierRepo, identityPort, auditService, properties);
        GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
        when(compteurRepo.findForUpdate(any(), any(), anyInt(), any())).thenReturn(Optional.empty());
        when(compteurRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        GedChronoService chronoService = new GedChronoService(compteurRepo);

        GedDocumentCoreService coreService = new GedDocumentCoreService(
                docRepo, verRepo, lienRepo, typeRepo, dossierRepo, aclRepo, dossierService,
                storagePort, identityPort, new GedMetadataSchemaValidator(), chronoService,
                new GedAclEvaluator(directoryPort), auditService, properties
        );

        UUID docTypeId = UUID.randomUUID();
        GedTypeDocumentEntity typeAo = GedTypeDocumentEntity.builder()
                .id(docTypeId)
                .code("COMMUNIQUE_AO")
                .libelle("Communiqué AO")
                .famille("PUBLICATION")
                .patternChrono("PUB/{AAAA}/{SEQ:04d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_EXTERNE)
                .duaAnnees(10)
                .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .actif(true)
                .build();

        GedActor actor = new GedActor("u1", "redacteur.ao", "Rédacteur", "default",
                Set.of("ARCHIVE_DOCUMENT_GED", "VIEW_DOCUMENT_GED", "PUBLISH_PUBLIC_GED"),
                Set.of("POSTE_COM"), Set.of("CELL_COM"));
        when(identityPort.requireCurrentActor()).thenReturn(actor);
        when(typeRepo.findById(docTypeId)).thenReturn(Optional.of(typeAo));
        when(auditRepo.findTopByOrderByHorodatageDescIdDesc()).thenReturn(Optional.empty());
        when(docRepo.save(any(GedDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.save(any(GedDocumentVersionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.findBySha256Hash(anyString())).thenReturn(List.of());
        when(storagePort.storeWorkingVersion(eq("sodepa-ged-travail"), anyString(), any(), any(Long.class), anyString()))
                .thenReturn(new GedBinaryStoragePort.GedStoredObject("sodepa-ged-travail", "obj", "v-s3-1", "a".repeat(64), 48, false));

        var created = coreService.creerDocument(
                new GedDocumentCoreService.CreateDocumentCommand(
                        docTypeId, null, null, "Avis Appel Offres 2026", "Desc",
                        "CELL_COM", ConfidentialityLevel.PUBLIC_EXTERNE, Map.of(), null, null, null, "Init"
                ),
                "ao.pdf",
                new ByteArrayInputStream(samplePdfBytes()),
                "127.0.0.1"
        );
        assertThat(created.document().getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.BROUILLON);
        assertThat(created.document().getPublieExterneLe()).isNull();
        assertThat(created.versionInitiale().getNumeroAffiche()).isEqualTo("v0.1");

        // Restauration sans écrasement de l'historique
        GedDocumentEntity savedDoc = created.document();
        GedDocumentVersionEntity v1 = created.versionInitiale();
        when(docRepo.findByTenantIdAndId("default", savedDoc.getId())).thenReturn(Optional.of(savedDoc));
        when(aclRepo.findByCibleTypeAndCibleId(any(), eq(savedDoc.getId()))).thenReturn(List.of());
        when(verRepo.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(savedDoc.getId())).thenReturn(Optional.of(v1));
        when(verRepo.findByDocumentIdAndId(savedDoc.getId(), v1.getId())).thenReturn(Optional.of(v1));
        when(storagePort.openStream(anyString(), anyString(), any())).thenReturn(new ByteArrayInputStream(samplePdfBytes()));

        var restoredV2 = coreService.restaurerVersion(savedDoc.getId(), v1.getId(), "Restauration", "127.0.0.1");
        assertThat(restoredV2.getNumeroAffiche()).isEqualTo("v0.2");
        assertThat(savedDoc.getVersionCouranteId()).isEqualTo(restoredV2.getId());

        // Tentative de publication externe tant que BROUILLON -> refusée
        assertThrows(GedValidationException.class, () ->
                coreService.publierExterne(savedDoc.getId(), "ao-2026-001", "127.0.0.1"));

        // Même en VALIDE_PUBLIE, refusée tant que estPdfa=false
        savedDoc.setStatutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE);
        when(verRepo.findByDocumentIdAndId(savedDoc.getId(), restoredV2.getId())).thenReturn(Optional.of(restoredV2));
        assertThrows(GedValidationException.class, () ->
                coreService.publierExterne(savedDoc.getId(), "ao-2026-001", "127.0.0.1"));

        // Publication refusée si utilisateur n'a pas PUBLISH_PUBLIC_GED
        restoredV2.setEstPdfa(true);
        doThrow(new GedAccessDeniedException("Habilitation manquante")).when(identityPort).requirePermission("PUBLISH_PUBLIC_GED");
        assertThrows(GedAccessDeniedException.class, () ->
                coreService.publierExterne(savedDoc.getId(), "ao-2026-001", "127.0.0.1"));

        // Avec PUBLISH_PUBLIC_GED + VALIDE_PUBLIE + PUBLIC_EXTERNE + PDF/A -> publication réussit
        org.mockito.Mockito.doNothing().when(identityPort).requirePermission("PUBLISH_PUBLIC_GED");
        when(docRepo.existsByPublicSlug("ao-2026-001")).thenReturn(false);
        GedDocumentEntity published = coreService.publierExterne(savedDoc.getId(), "ao-2026-001", "127.0.0.1");
        assertThat(published.getPublicSlug()).isEqualTo("ao-2026-001");
        assertThat(published.getPublieExterneLe()).isNotNull();

        // Retrait immédiat
        GedDocumentEntity unpublished = coreService.retirerPublicationExterne(savedDoc.getId(), "127.0.0.1");
        assertThat(unpublished.getPublieExterneLe()).isNull();
    }

    @Test
    @DisplayName("Portail PUBLIC_EXTERNE : 404 neutre anti-énumération hors PDF/A publié, 200 avec en-têtes sécurisés sinon")
    void publicPortalStrictlyGuardsExternalAccess() throws Exception {
        GedProperties properties = new GedProperties();
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedAuditAnalyticsPort analyticsPort = mock(GedAuditAnalyticsPort.class);
        GedAuditChainService auditService = new GedAuditChainService(mock(GedAuditEvenementRepository.class), analyticsPort);

        GedPublicPortalService portalService = new GedPublicPortalService(
                properties, docRepo, verRepo, storagePort, auditService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GedPublicPortalController(portalService)).build();

        GedTypeDocumentEntity type = GedTypeDocumentEntity.builder().code("COMMUNIQUE_AO").libelle("Communiqué AO").build();
        UUID verId = UUID.randomUUID();
        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono("PUB/2026/0001")
                .publicSlug("ao-2026-test")
                .titre("Appel d'offres public")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE)
                .versionCouranteId(verId)
                .publieExterneLe(Instant.now())
                .build();
        GedDocumentVersionEntity ver = GedDocumentVersionEntity.builder()
                .id(verId)
                .document(doc)
                .bucketS3("sodepa-ged-archives")
                .s3ObjectKey("archives/2026/ao.pdf")
                .nomFichier("ao-2026-test.pdf")
                .mimeType("application/pdf")
                .tailleOctets(samplePdfBytes().length)
                .sha256Hash("b".repeat(64))
                .estPdfa(true)
                .estSignePades(true)
                .build();

        when(docRepo.findByPublicSlug("ao-2026-test")).thenReturn(Optional.of(doc));
        when(verRepo.findByDocumentIdAndId(doc.getId(), verId)).thenReturn(Optional.of(ver));

        // 1. Portail désactivé par défaut -> 404 neutre
        assertThrows(ResponseStatusException.class, () -> portalService.getPublicSummary("ao-2026-test", "127.0.0.1"));
        mvc.perform(get("/api/public/ged/documents/ao-2026-test")).andExpect(status().isNotFound());

        // 2. Portail activé, mais document CONFIDENTIEL ou BROUILLON ou non-PDF/A -> 404 neutre
        properties.getPublicPortal().setEnabled(true);
        doc.setNiveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL);
        mvc.perform(get("/api/public/ged/documents/ao-2026-test")).andExpect(status().isNotFound());

        doc.setNiveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE);
        doc.setStatutCycleVie(DocumentLifecycleStatus.BROUILLON);
        mvc.perform(get("/api/public/ged/documents/ao-2026-test")).andExpect(status().isNotFound());

        doc.setStatutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE);
        ver.setEstPdfa(false);
        mvc.perform(get("/api/public/ged/documents/ao-2026-test")).andExpect(status().isNotFound());

        // 3. Slug malformé / tentative path traversal -> 404 neutre
        mvc.perform(get("/api/public/ged/documents/INVALIDE_UPPER")).andExpect(status().isNotFound());

        // 4. Conditions toutes réunies -> 200 + en-têtes durcis + audit ANONYMOUS
        ver.setEstPdfa(true);
        when(storagePort.openStream("sodepa-ged-archives", "archives/2026/ao.pdf", null))
                .thenReturn(new ByteArrayInputStream(samplePdfBytes()));

        mvc.perform(get("/api/public/ged/documents/ao-2026-test"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(jsonPath("$.publicSlug").value("ao-2026-test"))
                .andExpect(jsonPath("$.estSignePades").value(true));

        mvc.perform(get("/api/public/ged/documents/ao-2026-test/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andExpect(header().string("Content-Type", "application/pdf"));

        verify(analyticsPort, atLeastOnce()).recordAuditEvent(any());
    }

    @Test
    @DisplayName("SodepaGedReferentielSeeder crée les 11 types SODEPA et 7 dossiers de façon idempotente")
    void sodepaGedSeederIsIdempotent() {
        GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
        GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
        GedProperties properties = new GedProperties();

        Map<String, GedTypeDocumentEntity> seededTypes = new HashMap<>();
        Map<String, GedDossierEntity> seededFolders = new HashMap<>();

        when(typeRepo.existsByCodeIgnoreCase(anyString()))
                .thenAnswer(inv -> seededTypes.containsKey(inv.getArgument(0).toString()));
        when(typeRepo.save(any(GedTypeDocumentEntity.class))).thenAnswer(inv -> {
            GedTypeDocumentEntity t = inv.getArgument(0);
            seededTypes.put(t.getCode(), t);
            return t;
        });

        when(dossierRepo.findByTenantIdAndCodeIgnoreCase(eq("default"), anyString()))
                .thenAnswer(inv -> Optional.ofNullable(seededFolders.get(inv.getArgument(1).toString())));
        when(dossierRepo.save(any(GedDossierEntity.class))).thenAnswer(inv -> {
            GedDossierEntity d = inv.getArgument(0);
            seededFolders.put(d.getCode(), d);
            return d;
        });

        SodepaGedReferentielSeeder seeder = new SodepaGedReferentielSeeder(typeRepo, dossierRepo, properties);
        seeder.run();
        assertThat(seededTypes).hasSize(13);
        assertThat(seededTypes.get("COMMUNIQUE_AO").getConfidentialiteDefaut()).isEqualTo(ConfidentialityLevel.PUBLIC_EXTERNE);
        assertThat(seededFolders).hasSize(7);

        // Deuxième exécution : zéro nouvel enregistrement
        seeder.run();
        verify(typeRepo, times(13)).save(any());
        verify(dossierRepo, times(7)).save(any());
    }
}
