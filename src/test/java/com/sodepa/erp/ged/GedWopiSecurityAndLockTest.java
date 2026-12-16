package com.sodepa.erp.ged;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.ged.core.application.GedAclEvaluator;
import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedCollaboraSessionService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.application.GedLockService;
import com.sodepa.erp.ged.core.application.GedMetadataSchemaValidator;
import com.sodepa.erp.ged.core.application.GedTemplateMergeService;
import com.sodepa.erp.ged.core.application.GedWopiHostService;
import com.sodepa.erp.ged.core.application.GedWopiProofValidator;
import com.sodepa.erp.ged.core.application.GedWopiTokenService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedValidationException;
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
import com.sodepa.erp.ged.core.presentation.rest.GedWopiHostController;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedDistributedLockPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.share.erreurs.GestionnaireErreursApi;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.model.XWPFHeaderFooterPolicy;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Lot 2 GED : jetons WOPI HMAC, preuve RSA, Check-Out/Check-In, WOPI Host et fusion POI")
class GedWopiSecurityAndLockTest {

    private static final String STRONG_SECRET = "sodepa-ged-lot2-test-secret-key-minimum-32bytes!";

    private static GedDistributedLockPort noOpDistributedLock() {
        return new GedDistributedLockPort() {
            @Override
            public boolean tryAcquire(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean refresh(UUID documentId, String lockToken, Duration ttl) {
                return true;
            }

            @Override
            public boolean release(UUID documentId, String lockToken) {
                return true;
            }

            @Override
            public void forceRelease(UUID documentId) {
                // no-op
            }
        };
    }

    private static byte[] minimalValidDocxBytes() throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Document initial SODEPA");
            doc.write(out);
            return out.toByteArray();
        }
    }

    @Test
    @DisplayName("GedWopiTokenService impose un secret >= 32 octets, signe en HMAC-SHA256 et rejette falsification/expiration/autre doc")
    void wopiTokenServiceEnforcesSecretAndSignatures() {
        GedProperties props = new GedProperties();
        GedWopiTokenService service = new GedWopiTokenService(props, new ObjectMapper());
        UUID docId = UUID.randomUUID();

        var claims = new GedWopiTokenService.WopiTokenClaims(
                docId, "default", "u-alice", "alice", "Alice", true, "GED-1", Instant.now().plusSeconds(300));

        // 1. Secret vide -> fail-closed
        assertThrows(ResponseStatusException.class, () -> service.issueToken(claims));
        assertThrows(ResponseStatusException.class, () -> service.verifyToken("abc.def", docId));

        // 2. Secret < 32 octets -> fail-closed
        props.getEditor().setWopiTokenSecret("trop-court");
        assertThrows(ResponseStatusException.class, () -> service.issueToken(claims));

        // 3. Secret fort -> émission + vérification OK
        props.getEditor().setWopiTokenSecret(STRONG_SECRET);
        String token = service.issueToken(claims);
        var verified = service.verifyToken(token, docId);
        assertThat(verified.userId()).isEqualTo("u-alice");
        assertThat(verified.canWrite()).isTrue();
        assertThat(verified.sessionLockToken()).isEqualTo("GED-1");

        // 4. Autre documentId / signature falsifiée / expiré -> 401
        assertThrows(ResponseStatusException.class, () -> service.verifyToken(token, UUID.randomUUID()));
        String tampered = token.substring(0, token.length() - 2) + "xx";
        assertThrows(ResponseStatusException.class, () -> service.verifyToken(tampered, docId));

        var expiredClaims = new GedWopiTokenService.WopiTokenClaims(
                docId, "default", "u-alice", "alice", "Alice", true, null, Instant.now().minusSeconds(5));
        String expiredToken = service.issueToken(expiredClaims);
        assertThrows(ResponseStatusException.class, () -> service.verifyToken(expiredToken, docId));
    }

    @Test
    @DisplayName("GedWopiProofValidator vérifie les signatures RSA MS-WOPI, rotation oldKey et fenêtre temporelle ±20 min")
    void wopiProofValidatorVerifiesRsaProofAndRotation() throws Exception {
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair currentPair = kpg.generateKeyPair();
        KeyPair oldPair = kpg.generateKeyPair();
        KeyPair roguePair = kpg.generateKeyPair();

        GedProperties props = new GedProperties();
        props.getEditor().setRequireWopiProof(true);

        GedWopiProofValidator validator = new GedWopiProofValidator(
                props,
                () -> new GedWopiProofValidator.ProofKeyPair(
                        (RSAPublicKey) currentPair.getPublic(),
                        (RSAPublicKey) oldPair.getPublic()
                )
        );

        String accessToken = "tok-123";
        String url = "http://erp.sodepa.cm:8087/wopi/files/abc?access_token=tok-123";
        long nowTicks = GedWopiProofValidator.instantToDotNetTicks(Instant.now());
        String tsHeader = String.valueOf(nowTicks);
        byte[] proofInput = GedWopiProofValidator.buildProofBytes(accessToken, url, nowTicks);

        String proofCurrent = signRsaSha256(proofInput, currentPair.getPrivate());
        String proofOld = signRsaSha256(proofInput, oldPair.getPrivate());
        String proofRogue = signRsaSha256(proofInput, roguePair.getPrivate());

        // Preuve courante valide
        validator.validateOrThrow(accessToken, url, proofCurrent, null, tsHeader);

        // Rotation : Proof signé par oldKey -> accepté
        validator.validateOrThrow(accessToken, url, proofOld, proofCurrent, tsHeader);

        // En-têtes manquants -> 401
        assertThrows(ResponseStatusException.class, () -> validator.validateOrThrow(accessToken, url, null, null, tsHeader));

        // Horodatage expiré (25 min) -> 401
        long staleTicks = GedWopiProofValidator.instantToDotNetTicks(Instant.now().minusSeconds(1500));
        byte[] staleInput = GedWopiProofValidator.buildProofBytes(accessToken, url, staleTicks);
        String staleProof = signRsaSha256(staleInput, currentPair.getPrivate());
        assertThrows(ResponseStatusException.class,
                () -> validator.validateOrThrow(accessToken, url, staleProof, null, String.valueOf(staleTicks)));

        // URL altérée ou clé pirate -> 401
        assertThrows(ResponseStatusException.class,
                () -> validator.validateOrThrow(accessToken, url + "&evil=1", proofCurrent, null, tsHeader));
        assertThrows(ResponseStatusException.class,
                () -> validator.validateOrThrow(accessToken, url, proofRogue, null, tsHeader));
    }

    @Test
    @DisplayName("Verrouillage exclusif : Check-Out Alice -> Bob bascule en lecture seule -> Force-Unlock audité")
    void exclusiveLockForcesSecondUserToReadOnlyAndAuditsForceUnlock() {
        GedProperties props = new GedProperties();
        props.getEditor().setProvider(GedProperties.EditorProvider.COLLABORA);
        props.getEditor().setCollaboraPublicUrl("http://localhost:9980");
        props.getEditor().setWopiBaseUrl("http://host.docker.internal:8087");
        props.getEditor().setWopiTokenSecret(STRONG_SECRET);

        GedVerrouRepository verrouRepo = mock(GedVerrouRepository.class);
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedDirectoryPort directoryPort = mock(GedDirectoryPort.class);
        GedAuditAnalyticsPort analyticsPort = mock(GedAuditAnalyticsPort.class);
        GedAuditEvenementRepository auditRepo = mock(GedAuditEvenementRepository.class);

        AtomicReference<GedVerrouEntity> store = new AtomicReference<>();
        when(verrouRepo.findForUpdate(any(UUID.class))).thenAnswer(inv -> Optional.ofNullable(store.get()));
        when(verrouRepo.findByDocumentId(any(UUID.class))).thenAnswer(inv -> Optional.ofNullable(store.get()));
        when(verrouRepo.saveAndFlush(any(GedVerrouEntity.class))).thenAnswer(inv -> {
            GedVerrouEntity e = inv.getArgument(0);
            store.set(e);
            return e;
        });
        org.mockito.Mockito.doAnswer(inv -> {
            store.set(null);
            return null;
        }).when(verrouRepo).delete(any(GedVerrouEntity.class));

        GedAuditChainService auditService = new GedAuditChainService(auditRepo, analyticsPort);
        GedDossierService dossierService = new GedDossierService(dossierRepo, identityPort, auditService, props);
        GedAclEvaluator aclEvaluator = new GedAclEvaluator(directoryPort);

        GedLockService lockService = new GedLockService(
                verrouRepo, docRepo, dossierService, aclRepo, aclEvaluator, identityPort,
                auditService, noOpDistributedLock(), props
        );
        GedWopiTokenService tokenService = new GedWopiTokenService(props, new ObjectMapper());
        GedCollaboraSessionService sessionService = new GedCollaboraSessionService(
                props, docRepo, verRepo, dossierService, aclRepo, aclEvaluator,
                identityPort, lockService, tokenService, auditService
        );

        UUID docId = UUID.randomUUID();
        UUID verId = UUID.randomUUID();
        GedTypeDocumentEntity typeDoc = GedTypeDocumentEntity.builder().id(UUID.randomUUID()).code("NOTE_SERVICE").build();
        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(docId).tenantId("default").numeroChrono("NS/2026/DG/0001")
                .titre("Note confidentielle").typeDocument(typeDoc)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.PUBLIC_INTERNE)
                .uniteEmettriceCode("DG").auteurId("u-alice").versionCouranteId(verId)
                .build();
        GedDocumentVersionEntity ver = GedDocumentVersionEntity.builder()
                .id(verId).document(doc).numeroAffiche("v0.1").nomFichier("note.docx")
                .mimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .tailleOctets(2048).creeLe(Instant.now()).build();

        when(docRepo.findByTenantIdAndId("default", docId)).thenReturn(Optional.of(doc));
        when(verRepo.findByDocumentIdAndId(docId, verId)).thenReturn(Optional.of(ver));
        when(aclRepo.findByCibleTypeAndCibleId(any(), any())).thenReturn(List.of());
        when(auditRepo.findTopByOrderByHorodatageDescIdDesc()).thenReturn(Optional.empty());

        // 1. Alice ouvre en EDIT -> verrou exclusif acquis
        GedActor alice = new GedActor("u-alice", "alice", "Alice", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        when(identityPort.requireCurrentActor()).thenReturn(alice);
        when(identityPort.hasPermission("ARCHIVE_DOCUMENT_GED")).thenReturn(true);

        var aliceSession = sessionService.openSession(docId, "EDIT", "10.0.0.1");
        assertThat(aliceSession.modeEffectif()).isEqualTo("EDIT");
        assertThat(aliceSession.lockToken()).startsWith("GED-");
        assertThat(aliceSession.actionUrl()).contains("http://localhost:9980/browser/dist/cool.html?WOPISrc=");
        assertThat(aliceSession.actionUrl()).doesNotContain("permission=readonly");
        assertThat(aliceSession.activeLock().ownedByCurrentUser()).isTrue();
        assertThat(aliceSession.activeLock().lockToken()).isEqualTo(aliceSession.lockToken());

        // 2. Même avec une ACL WRITE explicite sur un document CONFIDENTIEL, Bob bascule en VIEW car Alice détient le verrou
        GedActor bob = new GedActor("u-bob", "bob", "Bob", "default",
                Set.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED"), Set.of(), Set.of("DG"));
        doc.setNiveauConfidentialite(ConfidentialityLevel.CONFIDENTIEL);
        var bobWriteAcl = com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity.builder()
                .id(UUID.randomUUID())
                .cibleType(com.sodepa.erp.ged.core.domain.GedAclTargetType.DOCUMENT)
                .cibleId(docId)
                .principalType(com.sodepa.erp.ged.core.domain.GedPrincipalType.USER)
                .principalId("u-bob")
                .droit(com.sodepa.erp.ged.core.domain.GedAclRight.WRITE)
                .deny(false)
                .accordePar("u-alice")
                .creeLe(Instant.now())
                .build();
        when(aclRepo.findByCibleTypeAndCibleId(
                com.sodepa.erp.ged.core.domain.GedAclTargetType.DOCUMENT, docId))
                .thenReturn(List.of(bobWriteAcl));
        when(identityPort.requireCurrentActor()).thenReturn(bob);

        var bobSession = sessionService.openSession(docId, "EDIT", "10.0.0.2");
        assertThat(bobSession.modeEffectif()).isEqualTo("VIEW");
        assertThat(bobSession.readOnlyReason()).isEqualTo("LOCKED_BY_OTHER");
        assertThat(bobSession.actionUrl()).contains("permission=readonly");
        assertThat(bobSession.watermarkText()).contains("CONFIDENTIEL").contains("bob");
        assertThat(bobSession.activeLock().ownedByCurrentUser()).isFalse();
        assertThat(bobSession.activeLock().detenteurNom()).isEqualTo("Alice");
        // Jamais de fuite du lockToken d'Alice vers Bob :
        assertThat(bobSession.activeLock().lockToken()).isNull();
        assertThat(tokenService.verifyToken(bobSession.accessToken(), docId).canWrite()).isFalse();

        // Bob ne peut ni renouveler ni libérer le verrou d'Alice
        assertThrows(ResponseStatusException.class, () -> lockService.checkOut(docId, "10.0.0.2"));
        assertThrows(ResponseStatusException.class, () -> lockService.heartbeat(docId, null, "10.0.0.2"));
        assertThrows(ResponseStatusException.class, () -> lockService.checkIn(docId, null, "vol", "10.0.0.2"));

        // 3. Force-unlock refusé sans FORCE_UNLOCK_GED ou sans motif >= 5 car., accepté avec permission + motif
        doThrow(new GedAccessDeniedException("Refus"))
                .when(identityPort).requirePermission("FORCE_UNLOCK_GED");
        assertThrows(GedAccessDeniedException.class, () -> lockService.forceUnlock(docId, "Urgence DG", "10.0.0.3"));

        org.mockito.Mockito.doNothing().when(identityPort).requirePermission("FORCE_UNLOCK_GED");
        assertThrows(GedValidationException.class, () -> lockService.forceUnlock(docId, "abc", "10.0.0.3"));

        lockService.forceUnlock(docId, "Poste rédacteur bloqué avant comité", "10.0.0.3");
        assertThat(store.get()).isNull();
        verify(auditRepo, org.mockito.Mockito.atLeastOnce()).save(any());
    }

    @Test
    @DisplayName("GedWopiHostController gère CheckFileInfo (filigrane + TRES_CONFIDENTIEL), LOCK/409/UNLOCK et PutFile autosave")
    void wopiHostControllerHandlesLifecycleAndSecurity() throws Exception {
        GedProperties props = new GedProperties();
        props.getEditor().setProvider(GedProperties.EditorProvider.COLLABORA);
        props.getEditor().setWopiTokenSecret(STRONG_SECRET);

        GedWopiTokenService tokenService = new GedWopiTokenService(props, new ObjectMapper());
        GedWopiProofValidator proofValidator = new GedWopiProofValidator(props, () -> null);

        GedVerrouRepository verrouRepo = mock(GedVerrouRepository.class);
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), mock(GedAuditAnalyticsPort.class));

        GedLockService lockService = new GedLockService(
                verrouRepo, docRepo,
                new GedDossierService(dossierRepo, identityPort, auditService, props),
                aclRepo, new GedAclEvaluator(mock(GedDirectoryPort.class)),
                identityPort, auditService, noOpDistributedLock(), props
        );

        AtomicReference<GedVerrouEntity> lockStore = new AtomicReference<>();
        when(verrouRepo.findForUpdate(any(UUID.class))).thenAnswer(inv -> Optional.ofNullable(lockStore.get()));
        when(verrouRepo.findByDocumentId(any(UUID.class))).thenAnswer(inv -> Optional.ofNullable(lockStore.get()));
        when(verrouRepo.saveAndFlush(any(GedVerrouEntity.class))).thenAnswer(inv -> {
            GedVerrouEntity v = inv.getArgument(0);
            lockStore.set(v);
            return v;
        });
        org.mockito.Mockito.doAnswer(inv -> {
            lockStore.set(null);
            return null;
        }).when(verrouRepo).delete(any(GedVerrouEntity.class));

        UUID docId = UUID.randomUUID();
        UUID ver1Id = UUID.randomUUID();
        GedTypeDocumentEntity typeDoc = GedTypeDocumentEntity.builder().id(UUID.randomUUID()).code("CONTRAT").build();
        GedDocumentEntity doc = GedDocumentEntity.builder()
                .id(docId).tenantId("default").numeroChrono("CTR/2026/0001")
                .titre("Contrat sensible").typeDocument(typeDoc)
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(ConfidentialityLevel.TRES_CONFIDENTIEL)
                .uniteEmettriceCode("DAJ").auteurId("u-alice").versionCouranteId(ver1Id)
                .build();

        byte[] initialDocx = minimalValidDocxBytes();
        AtomicReference<GedDocumentVersionEntity> latestVerRef = new AtomicReference<>(
                GedDocumentVersionEntity.builder()
                        .id(ver1Id).document(doc).numeroMajeur(0).numeroMineur(1).numeroAffiche("v0.1")
                        .bucketS3("sodepa-ged-travail").s3ObjectKey("default/2026/CONTRAT/" + docId + "/v0.1.docx")
                        .nomFichier("contrat.docx")
                        .mimeType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                        .tailleOctets(initialDocx.length).sha256Hash("a".repeat(64)).auteurId("u-alice")
                        .creeLe(Instant.now()).build()
        );

        when(docRepo.findByTenantIdAndId("default", docId)).thenReturn(Optional.of(doc));
        when(docRepo.findById(docId)).thenReturn(Optional.of(doc));
        when(verRepo.findByDocumentIdAndId(docId, ver1Id)).thenAnswer(inv -> Optional.of(latestVerRef.get()));
        when(verRepo.findByDocumentIdAndId(any(), any())).thenAnswer(inv -> Optional.of(latestVerRef.get()));
        when(verRepo.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(docId))
                .thenAnswer(inv -> Optional.of(latestVerRef.get()));
        when(verRepo.saveAndFlush(any(GedDocumentVersionEntity.class))).thenAnswer(inv -> {
            GedDocumentVersionEntity saved = inv.getArgument(0);
            latestVerRef.set(saved);
            return saved;
        });
        when(docRepo.save(any(GedDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(storagePort.openStream(anyString(), anyString(), any()))
                .thenReturn(new ByteArrayInputStream(initialDocx));
        when(storagePort.storeWorkingVersion(anyString(), anyString(), any(), any(Long.class), anyString()))
                .thenReturn(new GedBinaryStoragePort.GedStoredObject(
                        "sodepa-ged-travail", "obj-new", "s3-v2", "b".repeat(64), initialDocx.length, false));

        // Pré-verrou de session posé par Alice lors de openSession
        lockStore.set(GedVerrouEntity.builder()
                .documentId(docId).lockToken("GED-pre-1").detenteurId("u-alice").detenteurNom("Alice")
                .acquisLe(Instant.now()).expireLe(Instant.now().plusSeconds(1800)).build());

        String aliceToken = tokenService.issueToken(new GedWopiTokenService.WopiTokenClaims(
                docId, "default", "u-alice", "alice", "Alice", true, "GED-pre-1", Instant.now().plusSeconds(600)));

        GedWopiHostService wopiHostService = new GedWopiHostService(
                props, tokenService, proofValidator, docRepo, verRepo, lockService, storagePort, auditService);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new GedWopiHostController(wopiHostService))
                .setControllerAdvice(new GestionnaireErreursApi())
                .build();

        // 1. CheckFileInfo sans token -> 401
        mvc.perform(get("/wopi/files/" + docId)).andExpect(status().isUnauthorized());

        // 2. CheckFileInfo valide sur TRES_CONFIDENTIEL -> DisablePrint/DisableExport/DisableCopy + WatermarkText
        mvc.perform(get("/wopi/files/" + docId).param("access_token", aliceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.BaseFileName").value("contrat.docx"))
                .andExpect(jsonPath("$.UserCanWrite").value(true))
                .andExpect(jsonPath("$.DisablePrint").value(true))
                .andExpect(jsonPath("$.DisableExport").value(true))
                .andExpect(jsonPath("$.DisableCopy").value(true))
                .andExpect(jsonPath("$.WatermarkText").value(org.hamcrest.Matchers.containsString("TRES_CONFIDENTIEL")));

        // 3. GetFile -> 200 avec X-Content-Type-Options=nosniff
        mvc.perform(get("/wopi/files/" + docId + "/contents").param("access_token", aliceToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-WOPI-ItemVersion", "v0.1"));

        // 4. LOCK par Collabora promeut GED-pre-1 vers COLLAB-L1 puis GET_LOCK renvoie COLLAB-L1
        mvc.perform(post("/wopi/files/" + docId)
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Override", "LOCK")
                        .header("X-WOPI-Lock", "COLLAB-L1"))
                .andExpect(status().isOk());
        mvc.perform(post("/wopi/files/" + docId)
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Override", "GET_LOCK"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-WOPI-Lock", "COLLAB-L1"));

        // 5. LOCK concurrent discordant -> 409 + X-WOPI-Lock: COLLAB-L1
        mvc.perform(post("/wopi/files/" + docId)
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Override", "LOCK")
                        .header("X-WOPI-Lock", "LOCK-PIRATE"))
                .andExpect(status().isConflict())
                .andExpect(header().string("X-WOPI-Lock", "COLLAB-L1"));

        // 6. PutFile avec mauvais X-WOPI-Lock -> 409
        mvc.perform(post("/wopi/files/" + docId + "/contents")
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Lock", "WRONG")
                        .content(initialDocx))
                .andExpect(status().isConflict())
                .andExpect(header().string("X-WOPI-Lock", "COLLAB-L1"));

        // 7. PutFile avec binaire exécutable MZ déguisé -> 400 Bad Request
        mvc.perform(post("/wopi/files/" + docId + "/contents")
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Lock", "COLLAB-L1")
                        .content(new byte[]{0x4D, 0x5A, 0x00, 0x01}))
                .andExpect(status().isBadRequest());

        // 8. Deux auto-saves successifs -> créent v0.2 [AUTOSAVE] puis mettent à jour v0.2 en place
        mvc.perform(post("/wopi/files/" + docId + "/contents")
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Lock", "COLLAB-L1")
                        .header("X-COOL-WOPI-IsAutosave", "true")
                        .content(initialDocx))
                .andExpect(status().isOk())
                .andExpect(header().string("X-WOPI-ItemVersion", "v0.2"));

        mvc.perform(post("/wopi/files/" + docId + "/contents")
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Lock", "COLLAB-L1")
                        .header("X-LOOL-WOPI-IsAutosave", "true")
                        .content(initialDocx))
                .andExpect(status().isOk())
                .andExpect(header().string("X-WOPI-ItemVersion", "v0.2"));

        // 9. Sauvegarde explicite -> incrémente en v0.3
        mvc.perform(post("/wopi/files/" + docId + "/contents")
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Lock", "COLLAB-L1")
                        .content(initialDocx))
                .andExpect(status().isOk())
                .andExpect(header().string("X-WOPI-ItemVersion", "v0.3"));

        // 10. UNLOCK -> supprime le verrou
        mvc.perform(post("/wopi/files/" + docId)
                        .param("access_token", aliceToken)
                        .header("X-WOPI-Override", "UNLOCK")
                        .header("X-WOPI-Lock", "COLLAB-L1"))
                .andExpect(status().isOk());
        assertThat(lockStore.get()).isNull();
    }

    @Test
    @DisplayName("GedTemplateMergeService fusionne runs fragmentés/tableaux/en-têtes/pieds Word, neutralise formules Excel et valide uploads")
    void templateMergeServiceMergesWordExcelSafelyAndCreatesDocuments() throws Exception {
        GedTypeDocumentRepository typeRepo = mock(GedTypeDocumentRepository.class);
        GedChronoCompteurRepository compteurRepo = mock(GedChronoCompteurRepository.class);
        GedDocumentRepository docRepo = mock(GedDocumentRepository.class);
        GedDocumentVersionRepository verRepo = mock(GedDocumentVersionRepository.class);
        GedDocumentLienRepository lienRepo = mock(GedDocumentLienRepository.class);
        GedDossierRepository dossierRepo = mock(GedDossierRepository.class);
        GedAclRepository aclRepo = mock(GedAclRepository.class);
        GedBinaryStoragePort storagePort = mock(GedBinaryStoragePort.class);
        GedIdentityPort identityPort = mock(GedIdentityPort.class);
        GedProperties props = new GedProperties();

        GedAuditChainService auditService = new GedAuditChainService(
                mock(GedAuditEvenementRepository.class), mock(GedAuditAnalyticsPort.class));
        when(compteurRepo.findForUpdate(any(), any(), anyInt(), any())).thenReturn(Optional.empty());
        when(compteurRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        GedChronoService chronoService = new GedChronoService(compteurRepo);

        GedDocumentCoreService coreService = new GedDocumentCoreService(
                docRepo, verRepo, lienRepo, typeRepo, dossierRepo, aclRepo,
                new GedDossierService(dossierRepo, identityPort, auditService, props),
                storagePort, identityPort, new GedMetadataSchemaValidator(), chronoService,
                new GedAclEvaluator(mock(GedDirectoryPort.class)), auditService, props
        );
        GedDirectoryPort annuaire = mock(GedDirectoryPort.class);
        GedTemplateMergeService mergeService = new GedTemplateMergeService(
                typeRepo, new GedMetadataSchemaValidator(), chronoService,
                coreService, storagePort, identityPort, auditService, props, annuaire
        );

        // 1. Word .docx avec runs XML fragmentés + tableau + en-tête + pied de page
        byte[] fragmentedDocx;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph p = doc.createParagraph();
            p.createRun().setText("Référence : {{CH");
            p.createRun().setText("RONO}} — ");
            p.createRun().setText("{{TITRE}}");

            XWPFTable tbl = doc.createTable(1, 2);
            tbl.getRow(0).getCell(0).setText("Signataire");
            XWPFParagraph cellPara = tbl.getRow(0).getCell(1).getParagraphs().get(0);
            cellPara.createRun().setText("{{SIGNAT");
            cellPara.createRun().setText("AIRE}}");

            XWPFHeaderFooterPolicy policy = doc.createHeaderFooterPolicy();
            var header = policy.createHeader(XWPFHeaderFooterPolicy.DEFAULT);
            XWPFParagraph hp = header.createParagraph();
            hp.createRun().setText("EN-TETE {{UN");
            hp.createRun().setText("ITE}}");

            var footer = policy.createFooter(XWPFHeaderFooterPolicy.DEFAULT);
            footer.createParagraph().createRun().setText("PIED {{CHRONO}}");

            doc.write(out);
            fragmentedDocx = out.toByteArray();
        }

        byte[] mergedDocx = mergeService.mergeDocx(
                new ByteArrayInputStream(fragmentedDocx),
                Map.of("CHRONO", "NS/2026/0012", "TITRE", "Organisation comité", "SIGNATAIRE", "Le DG", "UNITE", "DG")
        );
        try (XWPFDocument resultDoc = new XWPFDocument(new ByteArrayInputStream(mergedDocx))) {
            assertThat(resultDoc.getParagraphs().get(0).getText()).isEqualTo("Référence : NS/2026/0012 — Organisation comité");
            assertThat(resultDoc.getTables().get(0).getRow(0).getCell(1).getText()).isEqualTo("Le DG");
            assertThat(resultDoc.getHeaderList().get(0).getParagraphs().get(0).getText()).isEqualTo("EN-TETE DG");
            assertThat(resultDoc.getFooterList().get(0).getParagraphs().get(0).getText()).isEqualTo("PIED NS/2026/0012");
        }

        // 2. Excel .xlsx avec tentative d'injection de formule (=, +, -)
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("SODEPA");
            Row r = sh.createRow(0);
            r.createCell(0).setCellValue("{{TITRE}}");
            r.createCell(1).setCellValue("{{DESCRIPTION}}");
            wb.write(out);
            xlsxBytes = out.toByteArray();
        }
        byte[] mergedXlsx = mergeService.mergeXlsx(
                new ByteArrayInputStream(xlsxBytes),
                Map.of("TITRE", "=CMD|' /C calc'!A0", "DESCRIPTION", "+1+1")
        );
        try (XSSFWorkbook resWb = new XSSFWorkbook(new ByteArrayInputStream(mergedXlsx))) {
            Cell c0 = resWb.getSheetAt(0).getRow(0).getCell(0);
            Cell c1 = resWb.getSheetAt(0).getRow(0).getCell(1);
            assertThat(c0.getStringCellValue()).startsWith("'=");
            assertThat(c1.getStringCellValue()).startsWith("'+");
        }

        // 3. uploadTypeTemplate rejette un PDF déguisé et accepte .docx
        UUID typeId = UUID.randomUUID();
        GedTypeDocumentEntity typeDoc = GedTypeDocumentEntity.builder()
                .id(typeId).code("NOTE_SERVICE").libelle("Note de service").famille("COURRIER")
                .patternChrono("NS/{AAAA}/{SEQ:04d}").confidentialiteDefaut(ConfidentialityLevel.RESTREINT_UNITE)
                .duaAnnees(10).sortFinal(DocumentRetentionDisposition.CONSERVATION_DEFINITIVE).actif(true).build();
        when(typeRepo.findById(typeId)).thenReturn(Optional.of(typeDoc));
        when(identityPort.requireCurrentActor()).thenReturn(
                new GedActor("u1", "admin.types", "Admin Types", "default",
                        Set.of("ADMIN_GED_TYPES", "ARCHIVE_DOCUMENT_GED"), Set.of(), Set.of("DG")));

        byte[] pdfBytes = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
        assertThrows(GedValidationException.class, () ->
                mergeService.uploadTypeTemplate(typeId, "modele.pdf", new ByteArrayInputStream(pdfBytes), "127.0.0.1"));

        Map<String, byte[]> storedContents = new HashMap<>();
        when(storagePort.storeWorkingVersion(anyString(), anyString(), any(), any(Long.class), anyString()))
                .thenAnswer(inv -> {
                    String key = inv.getArgument(1);
                    byte[] bytes = ((ByteArrayInputStream) inv.getArgument(2)).readAllBytes();
                    storedContents.put(key, bytes);
                    return new GedBinaryStoragePort.GedStoredObject(
                            "sodepa-ged-travail", key, "v1", "c".repeat(64), bytes.length, false);
                });
        when(typeRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        GedTypeDocumentEntity withTpl = mergeService.uploadTypeTemplate(
                typeId, "modele-note.docx", new ByteArrayInputStream(fragmentedDocx), "127.0.0.1");
        assertThat(withTpl.getModeleS3Key()).contains("modeles/NOTE_SERVICE/");

        // 4. Création depuis modèle par défaut (modeleS3Key=null) -> génère .docx SODEPA valide et archive v0.1
        typeDoc.setModeleS3Key(null);
        when(docRepo.save(any(GedDocumentEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.save(any(GedDocumentVersionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(verRepo.findBySha256Hash(anyString())).thenReturn(List.of());

        // Le document est émis au nom d'un poste occupé ; un autre poste est refusé.
        when(identityPort.postesEmetteurs()).thenReturn(List.of(new GedIdentityPort.GedPosteEmetteur(
                "POSTE_DG", "Directeur Général", "DG", "Direction Générale")));
        assertThrows(com.sodepa.erp.ged.core.domain.GedAccessDeniedException.class, () ->
                mergeService.createDocumentFromTemplate(new GedTemplateMergeService.CreateFromTemplateCommand(
                        typeId, null, null, "Note", null, "POSTE_DIRECTEUR_DAF", null,
                        ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null), "127.0.0.1"));
        // Un poste signataire inconnu ou fermé est refusé.
        when(annuaire.findPosteByCode("POSTE_FERME")).thenReturn(java.util.Optional.of(new GedDirectoryPort.GedOrgPoste(
                UUID.randomUUID(), "POSTE_FERME", "Ancien poste", "DG", null, false)));
        assertThrows(GedValidationException.class, () ->
                mergeService.createDocumentFromTemplate(new GedTemplateMergeService.CreateFromTemplateCommand(
                        typeId, null, null, "Note", null, "POSTE_DG", "POSTE_FERME",
                        ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null), "127.0.0.1"));

        var created = mergeService.createDocumentFromTemplate(
                new GedTemplateMergeService.CreateFromTemplateCommand(
                        typeId, null, null, "Note d'ouverture", "Contenu officiel", "POSTE_DG", null,
                        ConfidentialityLevel.PUBLIC_INTERNE, Map.of(), null, null, null
                ),
                "127.0.0.1"
        );
        assertThat(created.versionInitiale().getNomFichier()).endsWith(".docx");
        assertThat(storedContents.values().iterator().next()).startsWith(new byte[]{0x50, 0x4B, 0x03, 0x04});
    }

    private static String signRsaSha256(byte[] data, PrivateKey privateKey) throws Exception {
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(privateKey);
        sig.update(data);
        return Base64.getEncoder().encodeToString(sig.sign());
    }
}
