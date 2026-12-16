package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.DocumentRetentionDisposition;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.BatchSignItemResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.BatchSignResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.DocumentResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.ParapheurItemResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.SignatureIntegrityResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.VersionResponse;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedPdfConversionPort;
import com.sodepa.erp.ged.core.spi.GedSignaturePort;
import com.sodepa.erp.ged.core.spi.GedWorkflowPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrateur du cycle de vie strict des documents GED, du raccordement au moteur de workflow
 * ({@code DOCUMENT_GED}), du parapheur de signature PAdES avec QR Code et de l'archivage probant WORM.
 */
@Service
public class GedLifecycleService {

    private final GedProperties properties;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedDossierService dossierService;
    private final GedAclRepository aclRepository;
    private final GedAclEvaluator aclEvaluator;
    private final GedIdentityPort identityPort;
    private final GedLockService lockService;
    private final GedBinaryStoragePort storagePort;
    private final GedPdfConversionPort pdfConversionPort;
    private final GedSignaturePort signaturePort;
    private final GedWorkflowPort workflowPort;
    private final GedAuditChainService auditChainService;
    private final PlatformTransactionManager transactionManager;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GedLifecycleService(
            GedProperties properties,
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDossierService dossierService,
            GedAclRepository aclRepository,
            GedAclEvaluator aclEvaluator,
            GedIdentityPort identityPort,
            GedLockService lockService,
            GedBinaryStoragePort storagePort,
            GedPdfConversionPort pdfConversionPort,
            GedSignaturePort signaturePort,
            GedWorkflowPort workflowPort,
            GedAuditChainService auditChainService,
            @Autowired(required = false) PlatformTransactionManager transactionManager,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.properties = properties;
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.dossierService = dossierService;
        this.aclRepository = aclRepository;
        this.aclEvaluator = aclEvaluator;
        this.identityPort = identityPort;
        this.lockService = lockService;
        this.storagePort = storagePort;
        this.pdfConversionPort = pdfConversionPort;
        this.signaturePort = signaturePort;
        this.workflowPort = workflowPort;
        this.auditChainService = auditChainService;
        this.transactionManager = transactionManager;
        this.eventPublisher = eventPublisher;
    }

    public GedLifecycleService(
            GedProperties properties,
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDossierService dossierService,
            GedAclRepository aclRepository,
            GedAclEvaluator aclEvaluator,
            GedIdentityPort identityPort,
            GedLockService lockService,
            GedBinaryStoragePort storagePort,
            GedPdfConversionPort pdfConversionPort,
            GedSignaturePort signaturePort,
            GedWorkflowPort workflowPort,
            GedAuditChainService auditChainService,
            PlatformTransactionManager transactionManager
    ) {
        this(properties, documentRepository, versionRepository, dossierService, aclRepository, aclEvaluator,
                identityPort, lockService, storagePort, pdfConversionPort, signaturePort, workflowPort,
                auditChainService, transactionManager, null);
    }

    public GedLifecycleService(
            GedProperties properties,
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDossierService dossierService,
            GedAclRepository aclRepository,
            GedAclEvaluator aclEvaluator,
            GedIdentityPort identityPort,
            GedLockService lockService,
            GedBinaryStoragePort storagePort,
            GedPdfConversionPort pdfConversionPort,
            GedSignaturePort signaturePort,
            GedWorkflowPort workflowPort,
            GedAuditChainService auditChainService
    ) {
        this(properties, documentRepository, versionRepository, dossierService, aclRepository, aclEvaluator,
                identityPort, lockService, storagePort, pdfConversionPort, signaturePort, workflowPort,
                auditChainService, null);
    }

    @Transactional
    public GedDocumentEntity soumettreEnValidation(
            UUID documentId,
            UUID workflowDefIdOverride,
            String commentaire,
            String clientIp
    ) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.BROUILLON
                && doc.getStatutCycleVie() != DocumentLifecycleStatus.EN_REVISION) {
            throw new GedValidationException(
                    "Soumission en validation impossible depuis l'état : " + doc.getStatutCycleVie());
        }
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "DOCUMENT_SUBMIT_DENIED", clientIp);

        if (doc.getVersionCouranteId() == null) {
            throw new GedValidationException("Aucune version disponible à soumettre en validation.");
        }
        // Libère le verrou propre de l'éditeur ou bloque si détenu par un tiers.
        lockService.ensureUnlockedOrCheckInOwn(actor, doc, clientIp);

        UUID effectiveWfDefId = workflowDefIdOverride != null
                ? workflowDefIdOverride
                : doc.getTypeDocument().getWorkflowDefId();

        if (effectiveWfDefId != null) {
            Map<String, Object> wfContext = new LinkedHashMap<>();
            wfContext.put("numeroChrono", doc.getNumeroChrono());
            wfContext.put("titre", doc.getTitre());
            wfContext.put("typeDocumentCode", doc.getTypeDocument().getCode());
            wfContext.put("niveauConfidentialite", doc.getNiveauConfidentialite().name());
            if (doc.getUniteEmettriceCode() != null) {
                wfContext.put("uniteEmettriceCode", doc.getUniteEmettriceCode());
            }
            if (commentaire != null && !commentaire.isBlank()) {
                wfContext.put("commentaire", commentaire.trim());
            }

            GedWorkflowPort.GedWorkflowInstanceRef wfRef = workflowPort.startWorkflow(
                    new GedWorkflowPort.GedWorkflowStartCommand(
                            doc.getId(),
                            doc.getNumeroChrono(),
                            effectiveWfDefId,
                            null,
                            actor.userId(),
                            doc.getUniteEmettriceCode(),
                            wfContext
                    )
            );
            doc.setWorkflowInstanceId(wfRef.workflowInstanceId());
        } else {
            doc.setWorkflowInstanceId(null);
        }

        doc.setStatutCycleVie(DocumentLifecycleStatus.EN_VALIDATION);
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        Map<String, Object> auditDetails = new LinkedHashMap<>();
        auditDetails.put("chrono", saved.getNumeroChrono());
        if (saved.getWorkflowInstanceId() != null) {
            auditDetails.put("workflowInstanceId", saved.getWorkflowInstanceId().toString());
        }
        if (commentaire != null && !commentaire.isBlank()) {
            auditDetails.put("commentaire", commentaire.trim());
        }
        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                "DOCUMENT_SUBMITTED_FOR_VALIDATION",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                auditDetails
        );
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId);
        return saved;
    }

    @Transactional
    public GedDocumentEntity deciderValidationDirecte(
            UUID documentId,
            boolean approved,
            String motif,
            String clientIp
    ) {
        identityPort.requirePermission("WORKFLOW_DECISION");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.EN_VALIDATION) {
            throw new GedValidationException(
                    "Décision de validation refusée : le document est dans l'état " + doc.getStatutCycleVie());
        }
        if (doc.getWorkflowInstanceId() != null) {
            throw new GedValidationException(
                    "Ce document est piloté par un circuit de workflow actif : la décision doit être prise dans le circuit.");
        }
        requireDocumentAcl(actor, doc, GedAclRight.VALIDATE, "DOCUMENT_VALIDATE_DENIED", clientIp);

        return applyValidationOutcome(actor, doc, approved, motif, clientIp);
    }

    @Transactional
    public GedDocumentEntity onWorkflowDecision(
            UUID documentId,
            UUID workflowInstanceId,
            boolean approved,
            String motif,
            String clientIp
    ) {
        identityPort.requirePermission("WORKFLOW_DECISION");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        // Le circuit qui se clôt doit être celui du document : sans quoi un
        // autre circuit, lancé sur le même identifiant, trancherait à sa place.
        // Le rejeter reste permis (c'est la façon de le clore), sans effet sur le document.
        if (workflowInstanceId == null || !workflowInstanceId.equals(doc.getWorkflowInstanceId())) {
            if (approved) {
                throw new GedValidationException("Ce circuit n'est pas celui du document : sa décision est refusée.");
            }
            return doc;
        }
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.EN_VALIDATION) {
            throw new GedValidationException(
                    "Finalisation workflow impossible : document dans l'état " + doc.getStatutCycleVie());
        }
        return applyValidationOutcome(actor, doc, approved, motif, clientIp);
    }

    @Transactional
    public GedDocumentVersionEntity convertirVersionCouranteEnPdfa(UUID documentId, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        DocumentLifecycleStatus status = doc.getStatutCycleVie();
        if (status != DocumentLifecycleStatus.BROUILLON
                && status != DocumentLifecycleStatus.EN_REVISION
                && status != DocumentLifecycleStatus.A_SIGNER) {
            throw new GedValidationException(
                    "Conversion PDF/A-2b refusée dans l'état : " + status);
        }
        GedAclRight requiredRight = status.allowsEditing() ? GedAclRight.WRITE : GedAclRight.SIGN;
        requireDocumentAcl(actor, doc, requiredRight, "DOCUMENT_PDFA_CONVERT_DENIED", clientIp);

        GedDocumentVersionEntity current = loadCurrentVersionOrThrow(doc);
        byte[] sourceBytes = readVersionBytes(current);
        GedPdfConversionPort.ConvertedPdf converted = pdfConversionPort.convertToPdfA2b(
                current.getNomFichier(), current.getMimeType(), sourceBytes);

        int nextMajor = current.getNumeroMajeur();
        int nextMinor = current.getNumeroMineur() + 1;
        String label = "v" + nextMajor + "." + nextMinor;
        UUID newVersionId = UUID.randomUUID();
        String safePdfName = GedFileSecurityValidator.sanitizeFilename(converted.pdfFilename());
        String objectKey = buildWorkingObjectKey(
                tenantId, LocalDate.now().getYear(), doc.getTypeDocument().getCode(),
                doc.getId(), nextMajor, nextMinor, newVersionId, safePdfName);

        GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                properties.getStorage().getBucketTravail(),
                objectKey,
                new ByteArrayInputStream(converted.pdfBytes()),
                converted.pdfBytes().length,
                "application/pdf"
        );

        Instant now = Instant.now();
        GedDocumentVersionEntity savedVer = versionRepository.save(GedDocumentVersionEntity.builder()
                .id(newVersionId)
                .document(doc)
                .numeroMajeur(nextMajor)
                .numeroMineur(nextMinor)
                .numeroAffiche(label)
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(safePdfName)
                .mimeType("application/pdf")
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(converted.pdfaCompliant())
                .estSignePades(false)
                .estWormVerrouille(false)
                .statutOcr(current.getStatutOcr())
                .texteExtraitRef(current.getTexteExtraitRef())
                .texteExtrait(current.getTexteExtrait())
                .ocrTraiteLe(current.getOcrTraiteLe())
                .auteurId(actor.userId())
                .commentaireVersion("Conversion PDF/A-2b depuis " + current.getNumeroAffiche())
                .creeLe(now)
                .build());

        doc.setVersionCouranteId(savedVer.getId());
        doc.setModifieLe(now);
        documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                doc.getId(),
                savedVer.getId(),
                "DOCUMENT_CONVERTED_PDFA",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "version", label,
                        "pdfaCompliant", converted.pdfaCompliant(),
                        "sha256", stored.sha256Hex()
                )
        );
        publishIndexEvent(doc.getId(), savedVer.getId(), tenantId);
        return savedVer;
    }

    @Transactional(readOnly = true)
    public List<ParapheurItemResponse> listerParapheur(int limit) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        int safeLimit = Math.max(1, Math.min(limit, 100));

        List<GedDocumentEntity> candidates = documentRepository
                .findByTenantIdAndStatutCycleVieOrderByModifieLeDesc(
                        tenantId, DocumentLifecycleStatus.A_SIGNER, PageRequest.of(0, safeLimit));

        boolean hasSignPerm = identityPort.hasPermission("SIGN_DOCUMENT_GED");
        Instant now = Instant.now();
        List<ParapheurItemResponse> result = new ArrayList<>();
        for (GedDocumentEntity doc : candidates) {
            List<GedDossierEntity> ancestors = dossierService.getAncestorChain(tenantId, doc.getDossier());
            List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
            if (!aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.READ, now)) {
                continue;
            }
            boolean canSign = hasSignPerm && aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.SIGN, now);
            GedDocumentVersionEntity ver = doc.getVersionCouranteId() != null
                    ? versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId()).orElse(null)
                    : null;
            result.add(new ParapheurItemResponse(
                    DocumentResponse.from(doc, List.of()),
                    ver != null ? VersionResponse.from(ver) : null,
                    canSign
            ));
        }
        return result;
    }

    @Transactional
    public GedDocumentVersionEntity signerEtArchiverWorm(
            UUID documentId,
            String raison,
            String lieu,
            boolean archiverImmediatement,
            String clientIp
    ) {
        identityPort.requirePermission("SIGN_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.A_SIGNER) {
            throw new GedValidationException(
                    "Signature PAdES refusée : le document doit être en statut A_SIGNER (actuel : "
                            + doc.getStatutCycleVie() + ").");
        }
        requireDocumentAcl(actor, doc, GedAclRight.SIGN, "DOCUMENT_SIGN_DENIED", clientIp);

        GedDocumentVersionEntity current = loadCurrentVersionOrThrow(doc);
        GedTypeDocumentEntity typeDoc = doc.getTypeDocument();
        byte[] workingBytes = readVersionBytes(current);
        String pdfFilename = ensurePdfFilename(current.getNomFichier(), doc.getNumeroChrono());
        boolean pdfaCompliant = current.isEstPdfa();

        if (!"application/pdf".equalsIgnoreCase(current.getMimeType())
                || (typeDoc.isPdfaObligatoire() && !current.isEstPdfa())) {
            GedPdfConversionPort.ConvertedPdf converted = pdfConversionPort.convertToPdfA2b(
                    current.getNomFichier(), current.getMimeType(), workingBytes);
            workingBytes = converted.pdfBytes();
            pdfFilename = ensurePdfFilename(converted.pdfFilename(), doc.getNumeroChrono());
            pdfaCompliant = converted.pdfaCompliant();
            if (typeDoc.isPdfaObligatoire() && !pdfaCompliant) {
                throw new GedValidationException(
                        "Archivage refusé : la conversion PDF/A-2b est obligatoire pour le type " + typeDoc.getCode());
            }
        }

        String displayName = resolveDisplayName(actor);
        String signerFunction = (raison != null && !raison.isBlank())
                ? raison.trim()
                : actor.posteCodes().stream().findFirst().orElse("Signataire habilite");
        if (lieu != null && !lieu.isBlank()) {
            signerFunction = signerFunction + " (" + lieu.trim() + ")";
        }

        GedSignaturePort.GedSignedPdfResult signedResult = signaturePort.signPdf(
                new GedSignaturePort.GedSignatureCommand(
                        doc.getId(),
                        current.getId(),
                        doc.getNumeroChrono(),
                        actor.userId(),
                        displayName,
                        signerFunction,
                        properties.getSignature().getVerifyBaseUrl(),
                        workingBytes
                )
        );

        int nextMajor = computeNextMajor(doc);
        String versionLabel = "v" + nextMajor + ".0";
        UUID newVersionId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        int duaYears = typeDoc.getDuaAnnees();
        LocalDate retainUntil = today.plusYears(Math.max(1, duaYears));
        String archiveKey = buildArchiveObjectKey(
                tenantId, today.getYear(), typeDoc.getCode(), doc.getId(), nextMajor, newVersionId, pdfFilename);

        GedBinaryStoragePort.GedStoredObject stored = storagePort.archiveWithWormLock(
                properties.getStorage().getBucketArchives(),
                archiveKey,
                new ByteArrayInputStream(signedResult.signedPdfBytes()),
                signedResult.signedPdfBytes().length,
                "application/pdf",
                retainUntil
        );

        Instant now = Instant.now();
        GedDocumentVersionEntity archiveVersion = versionRepository.save(GedDocumentVersionEntity.builder()
                .id(newVersionId)
                .document(doc)
                .numeroMajeur(nextMajor)
                .numeroMineur(0)
                .numeroAffiche(versionLabel)
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(pdfFilename)
                .mimeType("application/pdf")
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(pdfaCompliant)
                .estSignePades(true)
                .estWormVerrouille(stored.wormLocked())
                .statutOcr(current.getStatutOcr())
                .texteExtraitRef(current.getTexteExtraitRef())
                .texteExtrait(current.getTexteExtrait())
                .ocrTraiteLe(current.getOcrTraiteLe())
                .auteurId(actor.userId())
                .commentaireVersion("Signature PAdES + Archivage WORM (" + versionLabel + ")")
                .codeVerification(signedResult.verificationCode())
                .signataireNom(displayName)
                .signeLe(signedResult.signedAt() != null ? signedResult.signedAt() : now)
                .signatureCertificatSujet(signedResult.certificateSubject())
                .signatureEmpreinteSha256(signedResult.signatureFingerprintSha256())
                .creeLe(now)
                .build());

        boolean definitiveArchive = archiverImmediatement
                || typeDoc.getSortFinal() == DocumentRetentionDisposition.CONSERVATION_DEFINITIVE;
        doc.setVersionCouranteId(archiveVersion.getId());
        doc.setDateFinDua(today.plusYears(Math.max(0, duaYears)));
        doc.setStatutCycleVie(definitiveArchive
                ? DocumentLifecycleStatus.ARCHIVE_PROBANT
                : DocumentLifecycleStatus.VALIDE_PUBLIE);
        doc.setModifieLe(now);
        documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                doc.getId(),
                archiveVersion.getId(),
                "DOCUMENT_SIGNED_PADES_WORM",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "version", versionLabel,
                        "codeVerification", signedResult.verificationCode(),
                        "sha256", stored.sha256Hex(),
                        "wormLocked", stored.wormLocked(),
                        "retainUntil", retainUntil.toString()
                )
        );
        publishIndexEvent(doc.getId(), archiveVersion.getId(), tenantId);
        return archiveVersion;
    }

    public BatchSignResponse signerParLot(
            List<UUID> documentIds,
            String raison,
            String lieu,
            boolean archiverImmediatement,
            String clientIp
    ) {
        identityPort.requirePermission("SIGN_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        if (documentIds == null || documentIds.isEmpty() || documentIds.size() > 50) {
            throw new GedValidationException("Le lot doit contenir entre 1 et 50 documents.");
        }

        List<UUID> uniqueIds = documentIds.stream().distinct().toList();
        List<BatchSignItemResponse> items = new ArrayList<>();
        int okCount = 0;

        for (UUID docId : uniqueIds) {
            try {
                GedDocumentVersionEntity signedVer = executeIsolatedSign(
                        docId, raison, lieu, archiverImmediatement, clientIp);
                GedDocumentEntity doc = signedVer.getDocument();
                items.add(new BatchSignItemResponse(
                        docId,
                        doc.getNumeroChrono(),
                        true,
                        doc.getStatutCycleVie().name(),
                        signedVer.getNumeroAffiche(),
                        signedVer.getCodeVerification(),
                        "Signé PAdES et archivé WORM"
                ));
                okCount++;
            } catch (Exception ex) {
                items.add(new BatchSignItemResponse(
                        docId,
                        null,
                        false,
                        null,
                        null,
                        null,
                        ex.getMessage() != null ? ex.getMessage() : "Échec de signature"
                ));
            }
        }

        return new BatchSignResponse(uniqueIds.size(), okCount, uniqueIds.size() - okCount, items);
    }

    @Transactional
    public GedDocumentEntity rejeterAuParapheur(UUID documentId, String motif, String clientIp) {
        identityPort.requirePermission("SIGN_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (motif == null || motif.trim().length() < 5) {
            throw new GedValidationException("Un motif de rejet d'au moins 5 caractères est obligatoire.");
        }
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.A_SIGNER) {
            throw new GedValidationException(
                    "Rejet parapheur impossible dans l'état : " + doc.getStatutCycleVie());
        }
        requireDocumentAcl(actor, doc, GedAclRight.SIGN, "DOCUMENT_SIGN_REJECT_DENIED", clientIp);

        doc.setStatutCycleVie(DocumentLifecycleStatus.EN_REVISION);
        doc.setWorkflowInstanceId(null);
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                "DOCUMENT_SIGNATURE_REJECTED",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("motif", motif.trim())
        );
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId);
        return saved;
    }

    @Transactional
    public GedDocumentEntity archiverProbantWorm(UUID documentId, String commentaire, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.VALIDE_PUBLIE) {
            throw new GedValidationException(
                    "Archivage probant WORM autorisé uniquement depuis l'état VALIDE_PUBLIE (actuel : "
                            + doc.getStatutCycleVie() + ").");
        }
        requireDocumentAcl(actor, doc, GedAclRight.VALIDATE, "DOCUMENT_ARCHIVE_DENIED", clientIp);

        GedDocumentVersionEntity current = loadCurrentVersionOrThrow(doc);
        if (!current.isEstWormVerrouille()) {
            GedDocumentVersionEntity archived = archiveUnsignedVersionInWorm(actor, doc, current, commentaire);
            doc.setVersionCouranteId(archived.getId());
        }

        if (doc.getDateFinDua() == null) {
            doc.setDateFinDua(LocalDate.now().plusYears(Math.max(0, doc.getTypeDocument().getDuaAnnees())));
        }
        doc.setStatutCycleVie(DocumentLifecycleStatus.ARCHIVE_PROBANT);
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                "DOCUMENT_ARCHIVED_WORM",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("chrono", saved.getNumeroChrono(),
                        "commentaire", commentaire != null ? commentaire.trim() : "")
        );
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId);
        return saved;
    }

    @Transactional
    public GedDocumentEntity marquerObsolete(UUID documentId, String motif, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (motif == null || motif.trim().length() < 5) {
            throw new GedValidationException("Un motif d'obsolescence d'au moins 5 caractères est obligatoire.");
        }
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getStatutCycleVie() != DocumentLifecycleStatus.VALIDE_PUBLIE
                && doc.getStatutCycleVie() != DocumentLifecycleStatus.ARCHIVE_PROBANT) {
            throw new GedValidationException(
                    "Passage à OBSOLETE autorisé uniquement depuis VALIDE_PUBLIE ou ARCHIVE_PROBANT.");
        }
        if (doc.isLegalHold()) {
            throw new GedValidationException(
                    "Document sous gel juridique (Legal Hold) : impossible de le passer en OBSOLETE.");
        }
        requireDocumentAcl(actor, doc, GedAclRight.VALIDATE, "DOCUMENT_OBSOLETE_DENIED", clientIp);

        // Retrait automatique de toute exposition externe pour respecter chk_ged_doc_public_externe_guard.
        doc.setPublieExterneLe(null);
        doc.setStatutCycleVie(DocumentLifecycleStatus.OBSOLETE);
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                "DOCUMENT_MARKED_OBSOLETE",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("motif", motif.trim())
        );
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId);
        return saved;
    }

    @Transactional(readOnly = true)
    public SignatureIntegrityResponse verifierIntegriteSignature(
            UUID documentId,
            UUID versionIdOrNull,
            String clientIp
    ) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);

        UUID targetVersionId = versionIdOrNull != null ? versionIdOrNull : doc.getVersionCouranteId();
        if (targetVersionId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune version disponible.");
        }
        GedDocumentVersionEntity ver = versionRepository.findByDocumentIdAndId(doc.getId(), targetVersionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version introuvable."));

        byte[] bytes = readVersionBytes(ver);
        String liveSha256 = sha256Hex(bytes);
        boolean shaIntact = liveSha256.equalsIgnoreCase(ver.getSha256Hash());

        boolean sigValid = false;
        String sigSubject = ver.getSignatureCertificatSujet();
        Instant sigDate = ver.getSigneLe();
        String msg;

        if (ver.isEstSignePades()) {
            GedSignaturePort.GedSignatureVerification check = signaturePort.verifySignedPdf(new ByteArrayInputStream(bytes));
            sigValid = shaIntact && check.valid() && check.intact();
            if (check.signerSubject() != null) {
                sigSubject = check.signerSubject();
            }
            if (check.signedAt() != null) {
                sigDate = check.signedAt();
            }
            msg = shaIntact ? check.message() : "Empreinte SHA-256 altérée : divergence entre MinIO et PostgreSQL.";
        } else {
            msg = shaIntact
                    ? "Empreinte SHA-256 intègre (version non scellée PAdES)."
                    : "Empreinte SHA-256 altérée !";
        }

        return new SignatureIntegrityResponse(
                doc.getId(),
                ver.getId(),
                ver.getNumeroAffiche(),
                ver.isEstSignePades(),
                ver.isEstPdfa(),
                ver.isEstWormVerrouille(),
                shaIntact,
                sigValid,
                ver.getSha256Hash(),
                liveSha256,
                ver.getCodeVerification(),
                ver.getSignataireNom(),
                sigDate,
                sigSubject,
                msg
        );
    }

    private GedDocumentEntity applyValidationOutcome(
            GedActor actor,
            GedDocumentEntity doc,
            boolean approved,
            String motif,
            String clientIp
    ) {
        String tenantId = doc.getTenantId();
        Instant now = Instant.now();

        if (!approved) {
            if (motif == null || motif.trim().length() < 3) {
                throw new GedValidationException("Un motif de rejet est obligatoire.");
            }
            doc.setStatutCycleVie(DocumentLifecycleStatus.EN_REVISION);
            doc.setWorkflowInstanceId(null);
            doc.setModifieLe(now);
            GedDocumentEntity saved = documentRepository.save(doc);

            auditChainService.record(
                    tenantId,
                    saved.getId(),
                    saved.getVersionCouranteId(),
                    "DOCUMENT_VALIDATION_REJECTED",
                    actor.userId(),
                    actor.username(),
                    saved.getUniteEmettriceCode(),
                    saved.getNiveauConfidentialite(),
                    saved.getStatutCycleVie(),
                    false,
                    true,
                    clientIp,
                    Map.of("motif", motif.trim())
            );
            return saved;
        }

        GedTypeDocumentEntity typeDoc = doc.getTypeDocument();
        if (typeDoc.isSignatureRequise()) {
            doc.setStatutCycleVie(DocumentLifecycleStatus.A_SIGNER);
            doc.setModifieLe(now);
            GedDocumentEntity saved = documentRepository.save(doc);

            auditChainService.record(
                    tenantId,
                    saved.getId(),
                    saved.getVersionCouranteId(),
                    "DOCUMENT_READY_FOR_SIGNATURE",
                    actor.userId(),
                    actor.username(),
                    saved.getUniteEmettriceCode(),
                    saved.getNiveauConfidentialite(),
                    saved.getStatutCycleVie(),
                    false,
                    true,
                    clientIp,
                    Map.of("chrono", saved.getNumeroChrono())
            );
            publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId);
            return saved;
        }

        GedDocumentVersionEntity current = loadCurrentVersionOrThrow(doc);
        GedDocumentVersionEntity archived = archiveUnsignedVersionInWorm(actor, doc, current, "Validation finale");
        doc.setVersionCouranteId(archived.getId());
        doc.setDateFinDua(LocalDate.now().plusYears(Math.max(0, typeDoc.getDuaAnnees())));
        doc.setStatutCycleVie(DocumentLifecycleStatus.VALIDE_PUBLIE);
        doc.setModifieLe(now);
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                archived.getId(),
                "DOCUMENT_VALIDATED_AND_ARCHIVED_WORM",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "version", archived.getNumeroAffiche(),
                        "sha256", archived.getSha256Hash(),
                        "wormLocked", archived.isEstWormVerrouille()
                )
        );
        publishIndexEvent(saved.getId(), archived.getId(), tenantId);
        return saved;
    }

    private void publishIndexEvent(UUID documentId, UUID versionId, String tenantId) {
        if (eventPublisher != null && documentId != null) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(documentId, versionId, tenantId, false, false));
        }
    }

    private GedDocumentVersionEntity archiveUnsignedVersionInWorm(
            GedActor actor,
            GedDocumentEntity doc,
            GedDocumentVersionEntity sourceVersion,
            String comment
    ) {
        GedTypeDocumentEntity typeDoc = doc.getTypeDocument();
        byte[] bytes = readVersionBytes(sourceVersion);
        String filename = sourceVersion.getNomFichier();
        String mimeType = sourceVersion.getMimeType();
        boolean pdfaCompliant = sourceVersion.isEstPdfa();

        if (typeDoc.isPdfaObligatoire() && (!"application/pdf".equalsIgnoreCase(mimeType) || !pdfaCompliant)) {
            GedPdfConversionPort.ConvertedPdf converted = pdfConversionPort.convertToPdfA2b(filename, mimeType, bytes);
            if (!converted.pdfaCompliant()) {
                throw new GedValidationException(
                        "Archivage WORM refusé : conformité PDF/A-2b requise pour " + typeDoc.getCode());
            }
            bytes = converted.pdfBytes();
            filename = ensurePdfFilename(converted.pdfFilename(), doc.getNumeroChrono());
            mimeType = "application/pdf";
            pdfaCompliant = true;
        }

        int nextMajor = computeNextMajor(doc);
        String label = "v" + nextMajor + ".0";
        UUID newVersionId = UUID.randomUUID();
        LocalDate today = LocalDate.now();
        LocalDate retainUntil = today.plusYears(Math.max(1, typeDoc.getDuaAnnees()));
        String archiveKey = buildArchiveObjectKey(
                doc.getTenantId(), today.getYear(), typeDoc.getCode(), doc.getId(), nextMajor, newVersionId, filename);

        GedBinaryStoragePort.GedStoredObject stored = storagePort.archiveWithWormLock(
                properties.getStorage().getBucketArchives(),
                archiveKey,
                new ByteArrayInputStream(bytes),
                bytes.length,
                mimeType,
                retainUntil
        );

        return versionRepository.save(GedDocumentVersionEntity.builder()
                .id(newVersionId)
                .document(doc)
                .numeroMajeur(nextMajor)
                .numeroMineur(0)
                .numeroAffiche(label)
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(filename)
                .mimeType(mimeType)
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(pdfaCompliant)
                .estSignePades(sourceVersion.isEstSignePades())
                .estWormVerrouille(stored.wormLocked())
                .statutOcr(sourceVersion.getStatutOcr())
                .auteurId(actor.userId())
                .commentaireVersion(comment != null && !comment.isBlank()
                        ? comment.trim() + " (" + label + ")"
                        : "Archivage probant WORM (" + label + ")")
                .codeVerification(sourceVersion.getCodeVerification())
                .signataireNom(sourceVersion.getSignataireNom())
                .signeLe(sourceVersion.getSigneLe())
                .signatureCertificatSujet(sourceVersion.getSignatureCertificatSujet())
                .signatureEmpreinteSha256(sourceVersion.getSignatureEmpreinteSha256())
                .creeLe(Instant.now())
                .build());
    }

    private GedDocumentVersionEntity executeIsolatedSign(
            UUID docId,
            String raison,
            String lieu,
            boolean archiverImmediatement,
            String clientIp
    ) {
        if (transactionManager == null) {
            return signerEtArchiverWorm(docId, raison, lieu, archiverImmediatement, clientIp);
        }
        TransactionTemplate tt = new TransactionTemplate(transactionManager);
        tt.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return tt.execute(status -> signerEtArchiverWorm(docId, raison, lieu, archiverImmediatement, clientIp));
    }

    private int computeNextMajor(GedDocumentEntity doc) {
        return versionRepository.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId())
                .map(v -> v.getNumeroMajeur() + 1)
                .orElse(1);
    }

    private byte[] readVersionBytes(GedDocumentVersionEntity version) {
        try (InputStream in = storagePort.openStream(
                version.getBucketS3(), version.getS3ObjectKey(), version.getS3VersionId())) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de lire le binaire de la version " + version.getNumeroAffiche(), ex);
        }
    }

    private GedDocumentVersionEntity loadCurrentVersionOrThrow(GedDocumentEntity doc) {
        if (doc.getVersionCouranteId() == null) {
            throw new GedValidationException("Aucune version courante sur ce document.");
        }
        return versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version courante introuvable."));
    }

    private GedDocumentEntity loadDocumentOrThrow(String tenantId, UUID documentId) {
        return documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
    }

    private void requireDocumentAcl(
            GedActor actor,
            GedDocumentEntity doc,
            GedAclRight right,
            String deniedAction,
            String clientIp
    ) {
        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(doc.getTenantId(), doc.getDossier());
        List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
        if (!aclEvaluator.isAllowed(actor, doc, ancestors, acls, right, Instant.now())) {
            auditChainService.record(
                    doc.getTenantId(),
                    doc.getId(),
                    doc.getVersionCouranteId(),
                    deniedAction,
                    actor.userId(),
                    actor.username(),
                    doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(),
                    doc.getStatutCycleVie(),
                    false,
                    false,
                    clientIp,
                    Map.of("requiredRight", right.name())
            );
            throw new GedAccessDeniedException("Accès refusé sur le document GED (" + right.name() + ").");
        }
    }

    private List<GedAclEntity> collectApplicableAcls(UUID documentId, List<GedDossierEntity> ancestors) {
        List<GedAclEntity> combined = new ArrayList<>(aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, documentId));
        if (ancestors != null && !ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            combined.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }
        return combined;
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }

    private static String resolveDisplayName(GedActor actor) {
        if (actor.displayName() != null && !actor.displayName().isBlank()) {
            return actor.displayName().trim();
        }
        return actor.username() != null ? actor.username() : actor.userId();
    }

    private static String ensurePdfFilename(String rawFilename, String chrono) {
        String safe = GedFileSecurityValidator.sanitizeFilename(rawFilename);
        if (safe.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return safe;
        }
        int dot = safe.lastIndexOf('.');
        String stem = dot > 0 ? safe.substring(0, dot) : (chrono != null ? chrono.replaceAll("[^A-Za-z0-9_-]", "_") : "document");
        return stem + ".pdf";
    }

    private static String buildWorkingObjectKey(
            String tenantId,
            int year,
            String typeCode,
            UUID documentId,
            int maj,
            int min,
            UUID versionId,
            String filename
    ) {
        String rawKey = tenantId + "/" + year + "/" + typeCode + "/" + documentId
                + "/v" + maj + "." + min + "_" + versionId + "_" + filename;
        return GedFileSecurityValidator.sanitizeObjectKey(rawKey);
    }

    private static String buildArchiveObjectKey(
            String tenantId,
            int year,
            String typeCode,
            UUID documentId,
            int maj,
            UUID versionId,
            String filename
    ) {
        String rawKey = "archives/" + tenantId + "/" + year + "/" + typeCode + "/" + documentId
                + "/v" + maj + ".0_" + versionId + "_" + filename;
        return GedFileSecurityValidator.sanitizeObjectKey(rawKey);
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }
}
