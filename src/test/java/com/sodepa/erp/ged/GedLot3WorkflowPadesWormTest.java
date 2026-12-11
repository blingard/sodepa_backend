package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.CollaboraPdfConversionAdapter;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedLifecycleService;
import com.sodepa.erp.ged.core.application.GedLockService;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedPdfWatermarkService;
import com.sodepa.erp.ged.core.application.GedPublicVerifyService;
import com.sodepa.erp.ged.core.application.InternalPadesSignatureAdapter;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedVerrouRepository;
import com.sodepa.erp.ged.core.presentation.rest.GedPublicVerifyController;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedSignaturePort;
import com.sodepa.erp.ged.core.spi.GedWorkflowPort;
import com.sodepa.erp.utils.Permissions;
import com.sodepa.erp.utils.UserManagementEnginePort;
import com.sodepa.erp.utils.UserOutput;
import com.sodepa.erp.workflow.application.WorkflowCompletionOrchestrator;
import com.sodepa.erp.workflow.application.WorkflowInstanceCompletedEvent;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Lot 3 GED : Workflow DOCUMENT_GED, PAdES + QR Code, WORM, Filigrane PDF & Vérification publique")
class GedLot3WorkflowPadesWormTest {

    @TempDir
    Path tempDir;

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Signature PAdES + QR Code : fail-closed sans keystore, valide avec PKCS#12 réel, détecte altération et shadow append")
    void padesSignatureIsCryptographicallyValidDetectsTamperAndFailsClosed() throws Exception {
        GedProperties props = new GedProperties();
        InternalPadesSignatureAdapter unconfigured = new InternalPadesSignatureAdapter(props);
        byte[] sourcePdf = buildSamplePdf("Document officiel SODEPA a signer");

        ResponseStatusException unconfiguredEx = assertThrows(ResponseStatusException.class, () ->
                unconfigured.signPdf(new GedSignaturePort.GedSignatureCommand(
                        UUID.randomUUID(), UUID.randomUUID(), "NS/2026/DG/0001",
                        "u1", "Desire Wetjeng", "DAF", "https://erp.sodepa.cm", sourcePdf)));
        assertThat(unconfiguredEx.getStatusCode().value()).isEqualTo(503);

        Path keystorePath = tempDir.resolve("sodepa-sign-test.p12");
        char[] ksPass = "SodepaTest#2026!".toCharArray();
        createTempPkcs12Keystore(keystorePath, ksPass, "sodepa-sign", "CN=Desire Wetjeng, O=SODEPA, C=CM");

        props.getSignature().setKeystorePath(keystorePath.toString());
        props.getSignature().setKeystorePassword(new String(ksPass));
        props.getSignature().setKeystoreType("PKCS12");
        props.getSignature().setKeyAlias("sodepa-sign");
        props.getSignature().setVerifyBaseUrl("https://erp.sodepa.cm");

        InternalPadesSignatureAdapter adapter = new InternalPadesSignatureAdapter(props);
        GedSignaturePort.GedSignedPdfResult signed = adapter.signPdf(new GedSignaturePort.GedSignatureCommand(
                UUID.randomUUID(), UUID.randomUUID(), "NS/2026/DG/0001",
                "u1", "Desire Wetjeng", "Directeur Financier", null, sourcePdf));

        assertThat(signed.verificationCode()).startsWith("GED-").hasSize(24);
        assertThat(signed.signatureFingerprintSha256()).hasSize(64);
        assertThat(signed.certificateSubject()).contains("Desire Wetjeng");

        // Vérification cryptographique PAdES réelle
        var okCheck = adapter.verifySignedPdf(new ByteArrayInputStream(signed.signedPdfBytes()));
        assertThat(okCheck.valid()).isTrue();
        assertThat(okCheck.intact()).isTrue();
        assertThat(okCheck.signerSubject()).contains("Desire Wetjeng");

        // Le tampon visuel contient le code de vérification dans la page signée
        try (PDDocument parsed = Loader.loadPDF(signed.signedPdfBytes())) {
            String text = new PDFTextStripper().getText(parsed);
            assertThat(text).contains(signed.verificationCode());
            assertThat(text).contains("SIGNE ELECTRONIQUEMENT (PAdES)");
        }

        // Altération d'un octet dans la plage signée -> détection immédiate
        byte[] tampered = signed.signedPdfBytes().clone();
        tampered[Math.min(120, tampered.length - 1)] ^= 0x55;
        var tamperedCheck = adapter.verifySignedPdf(new ByteArrayInputStream(tampered));
        assertThat(tamperedCheck.valid()).isFalse();
        assertThat(tamperedCheck.intact()).isFalse();

        // Shadow append en fin de PDF (hors ByteRange) -> rejeté également
        byte[] appended = new byte[signed.signedPdfBytes().length + 24];
        System.arraycopy(signed.signedPdfBytes(), 0, appended, 0, signed.signedPdfBytes().length);
        System.arraycopy("\n%injected comment\n".getBytes(StandardCharsets.US_ASCII), 0,
                appended, signed.signedPdfBytes().length, 19);
        var appendCheck = adapter.verifySignedPdf(new ByteArrayInputStream(appended));
        assertThat(appendCheck.valid()).isFalse();
        assertThat(appendCheck.intact()).isFalse();
    }

    @Test
    @DisplayName("Filigrane dynamique PDF : appliqué en interne sur CONFIDENTIEL et BROUILLON, absent si PUBLIC_INTERNE validé")
    void pdfWatermarkAppliedConditionallyOnInternalDownloads() throws Exception {
        GedProperties props = new GedProperties();
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedDossierService dossierService = mock(GedDossierService.class);
        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), mock(GedAuditAnalyticsPort.class));

        GedDocumentCoreService coreService = new GedDocumentCoreService(
                docRepo, verRepo, mock(GedDocumentLienRepository.class),
                mock(GedTypeDocumentRepository.class), mock(GedDossierRepository.class),
                aclRepo, dossierService, storagePort, identityPort,
                new GedMetadataSchemaValidator(),
                new com.sodepa.erp.ged.core.application.GedChronoService(mock(GedChronoCompteurRepository.class)),
                new GedAclEvaluator(mock(GedDirectoryPort.class)),
                auditService, props, new GedPdfWatermarkService()
        );

        byte[] cleanPdf = buildSamplePdf("Contenu confidentiel SODEPA");
        UUID docId = UUID.randomUUID();
        UUID verId = UUID.randomUUID();
        GedTypeDocumentEntity type = GedTypeDocumentEntity.builder().id(UUID.randomUUID()).code("NOTE_SERVICE").build();
        GedDocumentEntity confidentialDoc = GedDocumentEntity.builder()
                .id(docId)
                .tenantId("default")
                .numeroChrono("NS/2026/DG/0099")
                .titre("Note confidentielle")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL)
                .versionCouranteId(verId)
                .auteurId("u-alice")
                .build();
        GedDocumentVersionEntity ver = GedDocumentVersionEntity.builder()
                .id(verId)
                .document(confidentialDoc)
                .numeroMajeur(1).numeroMineur(0).numeroAffiche("v1.0")
                .bucketS3("sodepa-ged-archives").s3ObjectKey("archives/note.pdf")
                .nomFichier("note.pdf").mimeType("application/pdf")
                .tailleOctets(cleanPdf.length).sha256Hash(sha256(cleanPdf))
                .build();

        GedActor alice = new GedActor("u-alice", "alice.ndi", "Alice Ndi", "default",
                Set.of("VIEW_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        when(identityPort.requireCurrentActor()).thenReturn(alice);
        when(docRepo.findByTenantIdAndId("default", docId)).thenReturn(Optional.of(confidentialDoc));
        when(verRepo.findByDocumentIdAndId(docId, verId)).thenReturn(Optional.of(ver));
        when(dossierService.getAncestorChain("default", null)).thenReturn(List.of());
        when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenReturn(List.of(
                GedAclEntity.builder()
                        .id(UUID.randomUUID())
                        .cibleType(GedAclTargetType.DOCUMENT)
                        .cibleId(docId)
                        .principalType(GedPrincipalType.USER)
                        .principalId("u-alice")
                        .droit(GedAclRight.DOWNLOAD)
                        .deny(false)
                        .accordePar("u-admin")
                        .creeLe(Instant.now())
                        .build()
        ));
        when(storagePort.openStream("sodepa-ged-archives", "archives/note.pdf", null))
                .thenAnswer(inv -> new ByteArrayInputStream(cleanPdf));

        GedDocumentCoreService.VersionDownloadHandle dlConf = coreService.telechargerVersion(docId, verId, "127.0.0.1");
        assertThat(dlConf.watermarked()).isTrue();
        byte[] wmBytes = dlConf.stream().readAllBytes();
        assertThat(wmBytes.length).isEqualTo(dlConf.contentLength());
        try (PDDocument wmPdf = Loader.loadPDF(wmBytes)) {
            String text = new PDFTextStripper().getText(wmPdf).replace("\r", "").replace("\n", "");
            assertThat(text).contains("CONFIDENTIEL").contains("alice.ndi").contains("NS/2026/DG/0099");
        }

        // Document PUBLIC_INTERNE validé : pas de filigrane ; repassé en BROUILLON -> filigrane actif
        confidentialDoc.setNiveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE);
        GedDocumentCoreService.VersionDownloadHandle dlPublicInterne = coreService.telechargerVersion(docId, verId, "127.0.0.1");
        assertThat(dlPublicInterne.watermarked()).isFalse();
        assertThat(dlPublicInterne.stream().readAllBytes()).isEqualTo(cleanPdf);

        confidentialDoc.setStatutCycleVie(DocumentLifecycleStatus.BROUILLON);
        GedDocumentCoreService.VersionDownloadHandle dlDraft = coreService.telechargerVersion(docId, verId, "127.0.0.1");
        assertThat(dlDraft.watermarked()).isTrue();
    }

    @Test
    @DisplayName("Cycle de vie strict, verrou Check-Out bloquant, Workflow DOCUMENT_GED et Parapheur PAdES/WORM + Obsolescence")
    void lifecycleWorkflowOrchestratorParapheurAndWormEndToEnd() throws Exception {
        Path ksPath = tempDir.resolve("sodepa-e2e.p12");
        char[] ksPass = "P@sswordStrong2026".toCharArray();
        createTempPkcs12Keystore(ksPath, ksPass, "sig", "CN=Directeur General, O=SODEPA, C=CM");

        GedProperties props = new GedProperties();
        props.getSignature().setKeystorePath(ksPath.toString());
        props.getSignature().setKeystorePassword(new String(ksPass));
        props.getSignature().setVerifyBaseUrl("https://erp.sodepa.cm");

        Map<String, byte[]> objectStore = new HashMap<>();
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedDossierService dossierService = mock(GedDossierService.class);
        GedVerrouRepository verrouRepo = mock(GedVerrouRepository.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedWorkflowPort workflowPort = mock(GedWorkflowPort.class);
        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), mock(GedAuditAnalyticsPort.class));

        GedAclEvaluator aclEvaluator = new GedAclEvaluator(mock(GedDirectoryPort.class));
        GedLockService lockService = new GedLockService(
                verrouRepo, docRepo, dossierService, aclRepo, aclEvaluator, identityPort, auditService,
                mock(GedDistributedLockPort.class), props);
        InternalPadesSignatureAdapter padesAdapter = new InternalPadesSignatureAdapter(props);
        CollaboraPdfConversionAdapter pdfAdapter = new CollaboraPdfConversionAdapter(props);

        GedLifecycleService lifecycleService = new GedLifecycleService(
                props, docRepo, verRepo, dossierService, aclRepo, aclEvaluator,
                identityPort, lockService, storagePort, pdfAdapter, padesAdapter, workflowPort, auditService);

        UUID wfDefId = UUID.randomUUID();
        UUID wfInstanceId = UUID.randomUUID();
        GedTypeDocumentEntity typeMissive = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code("MISSIVE_DG")
                .libelle("Missive DG")
                .famille("COURRIER")
                .patternChrono("MSG/{AAAA}/{SEQ:04d}")
                .workflowDefId(wfDefId)
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_EXTERNE)
                .duaAnnees(5)
                .sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE)
                .signatureRequise(true)
                .pdfaObligatoire(false)
                .build();

        UUID docId = UUID.randomUUID();
        UUID v01Id = UUID.randomUUID();
        byte[] draftPdf = buildSamplePdf("Projet de missive DG SODEPA");
        objectStore.put("sodepa-ged-travail|draft/v01.pdf", draftPdf);

        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(docId)
                .tenantId("default")
                .numeroChrono("MSG/2026/0012")
                .titre("Missive officielle")
                .typeDocument(typeMissive)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE)
                .versionCouranteId(v01Id)
                .uniteEmettriceCode("DG")
                .auteurId("u-maker")
                .build();
        GedDocumentVersionEntity v01 = GedDocumentVersionEntity.builder()
                .id(v01Id)
                .document(doc)
                .numeroMajeur(0).numeroMineur(1).numeroAffiche("v0.1")
                .bucketS3("sodepa-ged-travail").s3ObjectKey("draft/v01.pdf")
                .nomFichier("missive.pdf").mimeType("application/pdf")
                .tailleOctets(draftPdf.length).sha256Hash(sha256(draftPdf))
                .build();

        GedActor maker = new GedActor("u-maker", "flora.fuben", "Flora Fuben", "default",
                Set.of("ARCHIVE_DOCUMENT_GED", "VIEW_DOCUMENT_GED"), Set.of("POSTE_COURRIER"), Set.of("DG"));
        GedActor dgSignataire = new GedActor("u-dg", "dg.sodepa", "Directeur General", "default",
                Set.of("VIEW_DOCUMENT_GED", "WORKFLOW_DECISION", "SIGN_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"),
                Set.of("POSTE_DG"), Set.of("DG"));

        when(docRepo.findByTenantIdAndId("default", docId)).thenReturn(Optional.of(doc));
        when(docRepo.save(any(GedDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.save(any(GedDocumentVersionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.findByDocumentIdAndId(eqOrAny(docId), any(UUID.class))).thenAnswer(inv -> {
            UUID reqVer = inv.getArgument(1);
            return reqVer.equals(v01Id) ? Optional.of(v01) : Optional.empty();
        });
        when(verRepo.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(docId)).thenReturn(Optional.of(v01));
        when(dossierService.getAncestorChain("default", null)).thenReturn(List.of());
        when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenReturn(List.of(
                GedAclEntity.builder()
                        .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(docId)
                        .principalType(GedPrincipalType.USER).principalId("u-dg")
                        .droit(GedAclRight.SIGN).deny(false).accordePar("u-maker").creeLe(Instant.now()).build(),
                GedAclEntity.builder()
                        .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(docId)
                        .principalType(GedPrincipalType.USER).principalId("u-dg")
                        .droit(GedAclRight.VALIDATE).deny(false).accordePar("u-maker").creeLe(Instant.now()).build()
        ));
        when(storagePort.openStream(anyString(), anyString(), any())).thenAnswer(inv -> {
            String key = inv.getArgument(0) + "|" + inv.getArgument(1);
            return new ByteArrayInputStream(objectStore.get(key));
        });
        when(storagePort.archiveWithWormLock(anyString(), anyString(), any(), any(Long.class), anyString(), any(LocalDate.class)))
                .thenAnswer(inv -> {
                    String b = inv.getArgument(0);
                    String k = inv.getArgument(1);
                    InputStream in = inv.getArgument(2);
                    byte[] saved = in.readAllBytes();
                    objectStore.put(b + "|" + k, saved);
                    return new GedBinaryStoragePort.GedStoredObject(b, k, "v-worm-1", sha256(saved), saved.length, true);
                });

        // 1. Verrou détenu par un tiers -> refus soumission 409 CONFLICT
        when(identityPort.requireCurrentActor()).thenReturn(maker);
        when(verrouRepo.findForUpdate(docId)).thenReturn(Optional.of(GedVerrouEntity.builder()
                .documentId(docId).lockToken("GED-OTHER").detenteurId("u-tiers").detenteurNom("Tiers Editeur")
                .acquisLe(Instant.now()).expireLe(Instant.now().plusSeconds(600)).build()));
        ResponseStatusException lockConflict = assertThrows(ResponseStatusException.class, () ->
                lifecycleService.soumettreEnValidation(docId, null, "Pret", "127.0.0.1"));
        assertThat(lockConflict.getStatusCode().value()).isEqualTo(409);

        // 2. Verrou libre -> soumission réussit et lance le workflow DOCUMENT_GED
        when(verrouRepo.findForUpdate(docId)).thenReturn(Optional.empty());
        when(workflowPort.startWorkflow(any())).thenReturn(new GedWorkflowPort.GedWorkflowInstanceRef(wfInstanceId, "EN_COURS"));
        GedDocumentEntity submitted = lifecycleService.soumettreEnValidation(docId, null, "Pour visa DG", "127.0.0.1");
        assertThat(submitted.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.EN_VALIDATION);
        assertThat(submitted.getWorkflowInstanceId()).isEqualTo(wfInstanceId);

        // 3. Anti-contournement : décision directe refusée quand un workflow actif existe
        when(identityPort.requireCurrentActor()).thenReturn(dgSignataire);
        assertThrows(GedValidationException.class, () ->
                lifecycleService.deciderValidationDirecte(docId, true, "bypass", "127.0.0.1"));

        // 4. Orchestrateur workflow termine l'instance DOCUMENT_GED sous l'identité du DG réel -> A_SIGNER
        WorkflowCompletionOrchestrator orchestrator = new WorkflowCompletionOrchestrator();
        UserManagementEnginePort userEngine = mock(UserManagementEnginePort.class);
        UUID dgUuid = UUID.randomUUID();
        UserOutput dgUser = UserOutput.builder()
                .id(dgUuid).username("dg.sodepa").nom("SODEPA").prenom("DG").actif(true)
                .permissions(Set.of(Permissions.WORKFLOW_DECISION)).telephones(Set.of()).build();
        when(userEngine.resolveAuthContext(dgUuid)).thenReturn(new UserManagementEnginePort.AuthContext(dgUser, Set.of()));
        ReflectionTestUtils.setField(orchestrator, "userManagementEnginePort", userEngine);
        ReflectionTestUtils.setField(orchestrator, "gedLifecycleService", lifecycleService);

        // Un autre circuit lancé sur ce document ne le valide pas ; le rejeter ne le rejette pas.
        assertThrows(GedValidationException.class, () -> orchestrator.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                UUID.randomUUID(), "WF-AUTRE", "DOCUMENT_GED", docId.toString(), "VISA", dgUuid, null)));
        lifecycleService.onWorkflowDecision(docId, UUID.randomUUID(), false, "rejet étranger", "127.0.0.1");
        assertThat(doc.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.EN_VALIDATION);

        orchestrator.onWorkflowCompleted(new WorkflowInstanceCompletedEvent(
                wfInstanceId, "WF-DOCUMENT_GED", "DOCUMENT_GED", docId.toString(), "SIGN_FINAL", dgUuid, null));
        assertThat(doc.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.A_SIGNER);

        // 5. Parapheur : signature PAdES + archivage WORM dans sodepa-ged-archives
        GedDocumentVersionEntity signedV10 = lifecycleService.signerEtArchiverWorm(
                docId, "Bon pour diffusion", "Yaounde", true, "127.0.0.1");
        assertThat(signedV10.getNumeroAffiche()).isEqualTo("v1.0");
        assertThat(signedV10.isEstSignePades()).isTrue();
        assertThat(signedV10.isEstWormVerrouille()).isTrue();
        assertThat(signedV10.getBucketS3()).isEqualTo("sodepa-ged-archives");
        assertThat(signedV10.getCodeVerification()).startsWith("GED-");
        assertThat(doc.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.ARCHIVE_PROBANT);
        assertThat(doc.getDateFinDua()).isEqualTo(LocalDate.now().plusYears(5));

        // 6. Vérification intégrité depuis GedLifecycleService
        when(verRepo.findByDocumentIdAndId(docId, signedV10.getId())).thenReturn(Optional.of(signedV10));
        var integrity = lifecycleService.verifierIntegriteSignature(docId, null, "127.0.0.1");
        assertThat(integrity.sha256Intact()).isTrue();
        assertThat(integrity.signatureCryptographiqueValide()).isTrue();

        // 7. Legal Hold bloque l'obsolescence ; une fois levé, marquerObsolete efface publieExterneLe
        doc.setPublieExterneLe(Instant.now());
        doc.setLegalHold(true);
        assertThrows(GedValidationException.class, () ->
                lifecycleService.marquerObsolete(docId, "Abrogation", "127.0.0.1"));

        doc.setLegalHold(false);
        GedDocumentEntity obsoleteDoc = lifecycleService.marquerObsolete(docId, "Remplace par nouvelle directive", "127.0.0.1");
        assertThat(obsoleteDoc.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.OBSOLETE);
        assertThat(obsoleteDoc.getPublieExterneLe()).isNull();
    }

    @Test
    @DisplayName("Parapheur : rejet motivé obligatoire renvoie en EN_REVISION et signature par lot isole les échecs")
    void batchSigningIsolatesFailuresAndRejectRequiresMotif() throws Exception {
        Path ksPath = tempDir.resolve("sodepa-batch.p12");
        char[] ksPass = "BatchPass#2026".toCharArray();
        createTempPkcs12Keystore(ksPath, ksPass, "sig", "CN=Chef Courrier, O=SODEPA, C=CM");

        GedProperties props = new GedProperties();
        props.getSignature().setKeystorePath(ksPath.toString());
        props.getSignature().setKeystorePassword(new String(ksPass));

        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedDossierService dossierService = mock(GedDossierService.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), mock(GedAuditAnalyticsPort.class));

        GedLifecycleService lifecycleService = new GedLifecycleService(
                props, docRepo, verRepo, dossierService, aclRepo, new GedAclEvaluator(mock(GedDirectoryPort.class)),
                identityPort, mock(GedLockService.class), storagePort,
                new CollaboraPdfConversionAdapter(props), new InternalPadesSignatureAdapter(props),
                mock(GedWorkflowPort.class), auditService);

        GedActor signer = new GedActor("u-sig", "sig.chef", "Chef Signataire", "default",
                Set.of("SIGN_DOCUMENT_GED", "VIEW_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        when(identityPort.requireCurrentActor()).thenReturn(signer);
        when(dossierService.getAncestorChain("default", null)).thenReturn(List.of());

        GedTypeDocumentEntity type = GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID()).code("NOTE").duaAnnees(2)
                .sortFinal(DocumentRetentionDisposition.ELIMINATION).signatureRequise(true).build();
        byte[] samplePdf = buildSamplePdf("Document lot");

        UUID okDocId = UUID.randomUUID();
        UUID okVerId = UUID.randomUUID();
        GedDocumentEntity okDoc = GedDocumentEntity.builder()
                .id(okDocId).tenantId("default").numeroChrono("NS/2026/001").titre("OK Doc")
                .typeDocument(type).statutCycleVie(DocumentLifecycleStatus.A_SIGNER)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE).versionCouranteId(okVerId)
                .auteurId("u-sig").build();
        GedDocumentVersionEntity okVer = GedDocumentVersionEntity.builder()
                .id(okVerId).document(okDoc).numeroMajeur(0).numeroMineur(1).numeroAffiche("v0.1")
                .bucketS3("sodepa-ged-travail").s3ObjectKey("ok.pdf").nomFichier("ok.pdf")
                .mimeType("application/pdf").tailleOctets(samplePdf.length).sha256Hash(sha256(samplePdf)).build();

        UUID badDocId = UUID.randomUUID();
        GedDocumentEntity badDoc = GedDocumentEntity.builder()
                .id(badDocId).tenantId("default").numeroChrono("NS/2026/002").titre("Bad State Doc")
                .typeDocument(type).statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE).auteurId("u-sig").build();

        when(aclRepo.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, okDocId)).thenReturn(List.of(
                GedAclEntity.builder()
                        .id(UUID.randomUUID()).cibleType(GedAclTargetType.DOCUMENT).cibleId(okDocId)
                        .principalType(GedPrincipalType.USER).principalId("u-sig")
                        .droit(GedAclRight.SIGN).deny(false).accordePar("u-sig").creeLe(Instant.now()).build()
        ));
        when(docRepo.findByTenantIdAndId("default", okDocId)).thenReturn(Optional.of(okDoc));
        when(docRepo.findByTenantIdAndId("default", badDocId)).thenReturn(Optional.of(badDoc));
        when(docRepo.save(any(GedDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.findByDocumentIdAndId(okDocId, okVerId)).thenReturn(Optional.of(okVer));
        when(verRepo.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(okDocId)).thenReturn(Optional.of(okVer));
        when(verRepo.save(any(GedDocumentVersionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(storagePort.openStream("sodepa-ged-travail", "ok.pdf", null)).thenReturn(new ByteArrayInputStream(samplePdf));
        when(storagePort.archiveWithWormLock(anyString(), anyString(), any(), any(Long.class), anyString(), any(LocalDate.class)))
                .thenReturn(new GedBinaryStoragePort.GedStoredObject("sodepa-ged-archives", "arch/ok.pdf", "v1", "c".repeat(64), 100, true));

        var batch = lifecycleService.signerParLot(List.of(okDocId, badDocId), "Visa lot", "Yaounde", false, "127.0.0.1");
        assertThat(batch.total()).isEqualTo(2);
        assertThat(batch.succesCount()).isEqualTo(1);
        assertThat(batch.echecCount()).isEqualTo(1);
        assertThat(okDoc.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.VALIDE_PUBLIE);

        // Préparation rejet au parapheur
        okDoc.setStatutCycleVie(DocumentLifecycleStatus.A_SIGNER);
        okDoc.setWorkflowInstanceId(UUID.randomUUID());
        assertThrows(GedValidationException.class, () ->
                lifecycleService.rejeterAuParapheur(okDocId, "non", "127.0.0.1"));
        GedDocumentEntity rejected = lifecycleService.rejeterAuParapheur(okDocId, "Piece annexe manquante", "127.0.0.1");
        assertThat(rejected.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.EN_REVISION);
        assertThat(rejected.getWorkflowInstanceId()).isNull();
    }

    @Test
    @DisplayName("Vérification publique QR Code (/api/public/ged/verify/{code}) : fail-closed 404 et zéro fuite de titre confidentiel")
    void publicVerifyFailClosedAndMinimizesConfidentialMetadata() throws Exception {
        Path ksPath = tempDir.resolve("sodepa-verify.p12");
        char[] ksPass = "VerifyPass#2026".toCharArray();
        createTempPkcs12Keystore(ksPath, ksPass, "sig", "CN=SG SODEPA, O=SODEPA, C=CM");

        GedProperties props = new GedProperties();
        props.getSignature().setKeystorePath(ksPath.toString());
        props.getSignature().setKeystorePassword(new String(ksPass));
        InternalPadesSignatureAdapter padesAdapter = new InternalPadesSignatureAdapter(props);

        var signed = padesAdapter.signPdf(new GedSignaturePort.GedSignatureCommand(
                UUID.randomUUID(), UUID.randomUUID(), "MSG/2026/0077",
                "u-sg", "Secretaire General", "SG", null, buildSamplePdf("Acte scelle")));

        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedAuditAnalyticsPort analyticsPort = mock(GedAuditAnalyticsPort.class);
        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), analyticsPort);

        GedPublicVerifyService verifyService = new GedPublicVerifyService(
                props, verRepo, storagePort, padesAdapter, auditService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GedPublicVerifyController(verifyService)).build();

        GedTypeDocumentEntity type = GedTypeDocumentEntity.builder().code("MISSIVE").libelle("Missive officielle").build();
        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono("MSG/2026/0077")
                .titre("Titre strictement confidentiel")
                .publicSlug("missive-2026-0077")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.ARCHIVE_PROBANT)
                .niveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL)
                .build();
        GedDocumentVersionEntity ver = GedDocumentVersionEntity.builder()
                .id(UUID.randomUUID())
                .document(doc)
                .numeroAffiche("v1.0")
                .bucketS3("sodepa-ged-archives")
                .s3ObjectKey("archives/msg.pdf")
                .sha256Hash(signed.signatureFingerprintSha256())
                .estPdfa(true)
                .estSignePades(true)
                .estWormVerrouille(true)
                .codeVerification(signed.verificationCode())
                .signataireNom("Secretaire General")
                .signeLe(signed.signedAt())
                .signatureCertificatSujet(signed.certificateSubject())
                .build();

        when(verRepo.findByCodeVerification(signed.verificationCode())).thenReturn(Optional.of(ver));
        when(storagePort.openStream("sodepa-ged-archives", "archives/msg.pdf", null))
                .thenAnswer(inv -> new ByteArrayInputStream(signed.signedPdfBytes()));

        // 1. Désactivé par défaut -> 404 neutre
        mvc.perform(get("/api/public/ged/verify/" + signed.verificationCode())).andExpect(status().isNotFound());

        // 2. Activé, document CONFIDENTIEL -> 200 mais titre & publicSlug restent NULL
        props.getSignature().setPublicVerifyEnabled(true);
        mvc.perform(get("/api/public/ged/verify/" + signed.verificationCode()))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.valide").value(true))
                .andExpect(jsonPath("$.integriteCryptographiqueVerifiee").value(true))
                .andExpect(jsonPath("$.estWormVerrouille").value(true))
                .andExpect(jsonPath("$.numeroChrono").value("MSG/2026/0077"))
                .andExpect(jsonPath("$.titre").value(nullValue()))
                .andExpect(jsonPath("$.publicSlug").value(nullValue()));

        // 3. PUBLIC_EXTERNE publié -> titre et publicSlug exposés
        doc.setNiveauConfidentialite(ConfidentialityLevel.PUBLIC_EXTERNE);
        doc.setPublieExterneLe(Instant.now());
        mvc.perform(get("/api/public/ged/verify/" + signed.verificationCode()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Titre strictement confidentiel"))
                .andExpect(jsonPath("$.publicSlug").value("missive-2026-0077"));

        // 4. Code inconnu ou malformé -> 404 neutre
        mvc.perform(get("/api/public/ged/verify/GED-INCONNU-9999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/ged/verify/bad!code")).andExpect(status().isNotFound());
    }

    private static UUID eqOrAny(UUID id) {
        return org.mockito.ArgumentMatchers.eq(id);
    }

    private static byte[] buildSamplePdf(String line) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f);
                cs.newLineAtOffset(60f, 700f);
                cs.showText(line);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private static void createTempPkcs12Keystore(Path path, char[] password, String alias, String dn) throws Exception {
        BouncyCastleProvider bc = new BouncyCastleProvider();
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair kp = kpg.generateKeyPair();

        Instant now = Instant.now();
        X500Name issuer = new X500Name(dn);
        JcaX509v3CertificateBuilder certBuilder = new JcaX509v3CertificateBuilder(
                issuer,
                BigInteger.valueOf(now.toEpochMilli()),
                Date.from(now.minusSeconds(60)),
                Date.from(now.plusSeconds(86400L * 365)),
                issuer,
                kp.getPublic()
        );
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA").setProvider(bc).build(kp.getPrivate());
        X509Certificate cert = new JcaX509CertificateConverter().setProvider(bc)
                .getCertificate(certBuilder.build(signer));

        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry(alias, kp.getPrivate(), password, new Certificate[]{cert});
        try (var out = Files.newOutputStream(path)) {
            ks.store(out, password);
        }
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
