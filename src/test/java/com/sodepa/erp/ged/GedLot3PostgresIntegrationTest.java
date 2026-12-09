package com.sodepa.erp.ged;

import com.sodepa.erp.ged.core.application.CollaboraPdfConversionAdapter;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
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
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedChronoCompteurRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedVerrouRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedWorkflowPort;
import com.sodepa.erp.support.PostgresIntegrationTest;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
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
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DisplayName("Intégration PostgreSQL Lot 3 : colonnes Liquibase 53.0, PAdES, WORM, unicité code_verification et garde-fou PUBLIC_EXTERNE")
class GedLot3PostgresIntegrationTest extends PostgresIntegrationTest {

    @TempDir
    Path tempDir;

    @Autowired
    private GedTypeDocumentRepository typeRepository;

    @Autowired
    private GedChronoCompteurRepository compteurRepository;

    @Autowired
    private GedDocumentRepository documentRepository;

    @Autowired
    private GedDocumentVersionRepository versionRepository;

    @Autowired
    private GedDocumentLienRepository lienRepository;

    @Autowired
    private GedDossierRepository dossierRepository;

    @Autowired
    private GedAclRepository aclRepository;

    @Autowired
    private GedVerrouRepository verrouRepository;

    @Autowired
    private GedAuditEvenementRepository auditRepository;

    @Test
    @DisplayName("Cycle complet PostgreSQL 15 : soumission -> validation -> signature PAdES + QR -> WORM -> verify -> obsolète")
    void fullLot3LifecyclePersistsInRealPostgresWithAuditChain() throws Exception {
        Path ksPath = tempDir.resolve("pg-lot3-sign.p12");
        char[] ksPass = "PgLot3#Keystore2026".toCharArray();
        createTempPkcs12Keystore(ksPath, ksPass, "sig", "CN=Signataire SODEPA PG, O=SODEPA, C=CM");

        GedProperties props = new GedProperties();
        props.getSignature().setKeystorePath(ksPath.toString());
        props.getSignature().setKeystorePassword(new String(ksPass));
        props.getSignature().setVerifyBaseUrl("https://erp.sodepa.cm");
        props.getSignature().setPublicVerifyEnabled(true);

        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        when(directoryPort.findAncestorUnitCodes(anyString())).thenReturn(List.of());
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedDistributedLockPort distributedLockPort = mock(GedDistributedLockPort.class);
        GedWorkflowPort workflowPort = mock(GedWorkflowPort.class);

        Map<String, byte[]> binaryStore = new HashMap<>();
        GedBinaryStoragePort storagePort = new GedBinaryStoragePort() {
            @Override
            public GedStoredObject storeWorkingVersion(String bucket, String objectKey, InputStream content, long len, String ct) {
                return saveObj(bucket, objectKey, content, false);
            }

            @Override
            public GedStoredObject archiveWithWormLock(String bucket, String objectKey, InputStream content, long len, String ct, LocalDate retainUntilDate) {
                return saveObj(bucket, objectKey, content, true);
            }

            @Override
            public InputStream openStream(String bucket, String objectKey, String versionId) {
                return new ByteArrayInputStream(binaryStore.get(bucket + "|" + objectKey));
            }

            @Override
            public void setLegalHold(String bucket, String objectKey, String versionId, boolean enabled) {
            }

            @Override
            public void deleteObjectIfUnlocked(String bucket, String objectKey, String versionId) {
            }

            private GedStoredObject saveObj(String bucket, String key, InputStream in, boolean worm) {
                try {
                    byte[] data = in.readAllBytes();
                    binaryStore.put(bucket + "|" + key, data);
                    String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
                    return new GedStoredObject(bucket, key, "s3-v-" + UUID.randomUUID(), sha, data.length, worm);
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }
        };

        PostgresGedAuditAnalyticsAdapter analyticsAdapter = new PostgresGedAuditAnalyticsAdapter(auditRepository);
        GedAuditChainService auditService = new GedAuditChainService(auditRepository, analyticsAdapter);
        GedDossierService dossierService = new GedDossierService(dossierRepository, identityPort, auditService, props);
        GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);
        GedLockService lockService = new GedLockService(
                verrouRepository, documentRepository, dossierService, aclRepository,
                aclEvaluator, identityPort, auditService, distributedLockPort, props);
        GedChronoService chronoService = new GedChronoService(compteurRepository);
        GedDocumentCoreService coreService = new GedDocumentCoreService(
                documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository,
                aclRepository, dossierService, storagePort, identityPort, new GedMetadataSchemaValidator(),
                chronoService, aclEvaluator, auditService, props, new GedPdfWatermarkService());

        InternalPadesSignatureAdapter padesAdapter = new InternalPadesSignatureAdapter(props);
        CollaboraPdfConversionAdapter pdfAdapter = new CollaboraPdfConversionAdapter(props);
        GedLifecycleService lifecycleService = new GedLifecycleService(
                props, documentRepository, versionRepository, dossierService, aclRepository,
                aclEvaluator, identityPort, lockService, storagePort, pdfAdapter, padesAdapter, workflowPort, auditService);
        GedPublicVerifyService verifyService = new GedPublicVerifyService(
                props, versionRepository, storagePort, padesAdapter, auditService);

        String code = "LOT3_" + UUID.randomUUID().toString().substring(0, 8);
        GedTypeDocumentEntity type = typeRepository.save(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle("Type Test Lot 3")
                .famille("COURRIER")
                .patternChrono(code + "/{AAAA}/{SEQ:04d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_EXTERNE)
                .duaAnnees(5)
                .sortFinal(DocumentRetentionDisposition.ELIMINATION)
                .signatureRequise(true)
                .pdfaObligatoire(false)
                .actif(true)
                .creeLe(Instant.now())
                .build());

        GedActor actor = new GedActor("u-pg-lot3", "sg.pg", "SG Postgres", "default",
                Set.of("ARCHIVE_DOCUMENT_GED", "VIEW_DOCUMENT_GED", "WORKFLOW_DECISION",
                        "SIGN_DOCUMENT_GED", "PUBLISH_PUBLIC_GED"),
                Set.of("POSTE_SG"), Set.of("DG"));
        when(identityPort.requireCurrentActor()).thenReturn(actor);
        when(identityPort.hasPermission(anyString())).thenReturn(true);

        var created = coreService.creerDocument(
                new GedDocumentCoreService.CreateDocumentCommand(
                        type.getId(), null, null, "Arrete PG Lot 3", "Test E2E",
                        "DG", ConfidentialityLevel.PUBLIC_EXTERNE, Map.of(), null, null, null, "Init"
                ),
                "arrete.pdf",
                new ByteArrayInputStream(buildSamplePdf("Arrete officiel SODEPA PostgreSQL")),
                "127.0.0.1"
        );
        UUID docId = created.document().getId();

        // Accord ACL explicite de gouvernance (VALIDATE + SIGN) sur le document dans PostgreSQL
        aclRepository.saveAndFlush(GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(GedAclTargetType.DOCUMENT)
                .cibleId(docId)
                .principalType(GedPrincipalType.USER)
                .principalId("u-pg-lot3")
                .droit(GedAclRight.VALIDATE)
                .deny(false)
                .accordePar("u-pg-lot3")
                .creeLe(Instant.now())
                .build());
        aclRepository.saveAndFlush(GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(GedAclTargetType.DOCUMENT)
                .cibleId(docId)
                .principalType(GedPrincipalType.USER)
                .principalId("u-pg-lot3")
                .droit(GedAclRight.SIGN)
                .deny(false)
                .accordePar("u-pg-lot3")
                .creeLe(Instant.now())
                .build());

        GedDocumentEntity submitted = lifecycleService.soumettreEnValidation(docId, null, "Soumis PG", "127.0.0.1");
        assertThat(submitted.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.EN_VALIDATION);

        GedDocumentEntity validated = lifecycleService.deciderValidationDirecte(docId, true, "OK", "127.0.0.1");
        assertThat(validated.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.A_SIGNER);

        assertThat(lifecycleService.listerParapheur(50))
                .extracting(item -> item.document().id())
                .contains(docId);

        GedDocumentVersionEntity signed = lifecycleService.signerEtArchiverWorm(
                docId, "Scellement PG", "Yaounde", false, "127.0.0.1");
        assertThat(signed.getCodeVerification()).startsWith("GED-");
        assertThat(signed.getSignataireNom()).isEqualTo("SG Postgres");
        assertThat(signed.getSignatureCertificatSujet()).contains("Signataire SODEPA PG");
        assertThat(signed.getSignatureEmpreinteSha256()).hasSize(64);
        assertThat(signed.isEstWormVerrouille()).isTrue();

        GedDocumentEntity afterSign = documentRepository.findById(docId).orElseThrow();
        assertThat(afterSign.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.VALIDE_PUBLIE);

        // Archivage probant WORM puis publication publique externe (simule PDF/A activé sur version signée pour test garde-fou)
        signed.setEstPdfa(true);
        versionRepository.save(signed);
        coreService.publierExterne(docId, null, "127.0.0.1");

        GedDocumentEntity archivedWorm = lifecycleService.archiverProbantWorm(docId, "Versement SAE", "127.0.0.1");
        assertThat(archivedWorm.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.ARCHIVE_PROBANT);

        // Vérification publique par QR code
        var certResp = verifyService.verifyByCode(signed.getCodeVerification(), "127.0.0.1");
        assertThat(certResp.valide()).isTrue();
        assertThat(certResp.integriteCryptographiqueVerifiee()).isTrue();
        assertThat(certResp.publicSlug()).isNotBlank();

        // Passage OBSOLETE retire publieExterneLe pour respecter chk_ged_doc_public_externe_guard en PostgreSQL
        GedDocumentEntity obsolete = lifecycleService.marquerObsolete(docId, "Fin d'effet PG", "127.0.0.1");
        assertThat(obsolete.getStatutCycleVie()).isEqualTo(DocumentLifecycleStatus.OBSOLETE);
        assertThat(obsolete.getPublieExterneLe()).isNull();

        // Chaîne d'audit SHA-256 tracée de bout en bout
        List<GedAuditEvenementEntity> trail = auditRepository.findByTenantIdAndDocumentIdOrderByHorodatageDesc(
                "default", docId, org.springframework.data.domain.PageRequest.of(0, 20));
        assertThat(trail).extracting(GedAuditEvenementEntity::getAction).contains(
                "DOCUMENT_SUBMITTED_FOR_VALIDATION",
                "DOCUMENT_READY_FOR_SIGNATURE",
                "DOCUMENT_SIGNED_PADES_WORM",
                "DOCUMENT_PUBLIC_PUBLISHED",
                "DOCUMENT_ARCHIVED_WORM",
                "PUBLIC_SIGNATURE_VERIFY",
                "DOCUMENT_MARKED_OBSOLETE"
        );
    }

    @Test
    @DisplayName("La contrainte unique uk_ged_version_code_verification rejette deux versions avec le même code QR")
    void uniqueVerificationCodeConstraintEnforcedInPostgres() {
        String code = "LOT3_UNIQ_" + UUID.randomUUID().toString().substring(0, 8);
        GedTypeDocumentEntity type = typeRepository.saveAndFlush(GedTypeDocumentEntity.builder()
                .id(UUID.randomUUID())
                .code(code)
                .libelle("Type Uniq Code")
                .famille("NOTE")
                .patternChrono(code + "/{AAAA}/{SEQ:04d}")
                .confidentialiteDefaut(ConfidentialityLevel.PUBLIC_INTERNE)
                .duaAnnees(5)
                .sortFinal(DocumentRetentionDisposition.ELIMINATION)
                .actif(true)
                .creeLe(Instant.now())
                .build());

        GedDocumentEntity doc = documentRepository.saveAndFlush(GedDocumentEntity.builder()
                .id(UUID.randomUUID())
                .tenantId("default")
                .numeroChrono(code + "/2026/0001")
                .titre("Test unicité code vérification")
                .typeDocument(type)
                .statutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE)
                .auteurId("u-1")
                .creeLe(Instant.now())
                .build());

        String sharedCode = "GED-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
        versionRepository.saveAndFlush(GedDocumentVersionEntity.builder()
                .id(UUID.randomUUID())
                .document(doc)
                .numeroMajeur(1).numeroMineur(0).numeroAffiche("v1.0")
                .bucketS3("sodepa-ged-archives").s3ObjectKey("a/v1.pdf")
                .nomFichier("v1.pdf").mimeType("application/pdf")
                .tailleOctets(128).sha256Hash("a".repeat(64))
                .estSignePades(true).codeVerification(sharedCode)
                .auteurId("u-1").creeLe(Instant.now()).build());

        assertThrows(DataIntegrityViolationException.class, () -> versionRepository.saveAndFlush(
                GedDocumentVersionEntity.builder()
                        .id(UUID.randomUUID())
                        .document(doc)
                        .numeroMajeur(2).numeroMineur(0).numeroAffiche("v2.0")
                        .bucketS3("sodepa-ged-archives").s3ObjectKey("a/v2.pdf")
                        .nomFichier("v2.pdf").mimeType("application/pdf")
                        .tailleOctets(128).sha256Hash("b".repeat(64))
                        .estSignePades(true).codeVerification(sharedCode)
                        .auteurId("u-1").creeLe(Instant.now()).build()
        ));
    }

    private static byte[] buildSamplePdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12f);
                cs.newLineAtOffset(50f, 700f);
                cs.showText(text);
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
}
