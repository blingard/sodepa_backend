package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service métier principal de gestion des documents logiques GED, versions binaires MinIO,
 * liens transverses et publication externe sécurisée.
 */
@Service
public class GedDocumentCoreService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{3,120}$");
    private static final DateTimeFormatter WATERMARK_UTC = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'")
            .withZone(ZoneOffset.UTC);

    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedDocumentLienRepository lienRepository;
    private final GedTypeDocumentRepository typeRepository;
    private final GedDossierRepository dossierRepository;
    private final GedAclRepository aclRepository;
    private final GedDossierService dossierService;
    private final GedBinaryStoragePort storagePort;
    private final GedIdentityPort identityPort;
    private final GedMetadataSchemaValidator schemaValidator;
    private final GedChronoService chronoService;
    private final GedAclEvaluator aclEvaluator;
    private final GedAuditChainService auditChainService;
    private final GedProperties properties;
    private final GedPdfWatermarkService pdfWatermarkService;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GedDocumentCoreService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDocumentLienRepository lienRepository,
            GedTypeDocumentRepository typeRepository,
            GedDossierRepository dossierRepository,
            GedAclRepository aclRepository,
            GedDossierService dossierService,
            GedBinaryStoragePort storagePort,
            GedIdentityPort identityPort,
            GedMetadataSchemaValidator schemaValidator,
            GedChronoService chronoService,
            GedAclEvaluator aclEvaluator,
            GedAuditChainService auditChainService,
            GedProperties properties,
            GedPdfWatermarkService pdfWatermarkService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.lienRepository = lienRepository;
        this.typeRepository = typeRepository;
        this.dossierRepository = dossierRepository;
        this.aclRepository = aclRepository;
        this.dossierService = dossierService;
        this.storagePort = storagePort;
        this.identityPort = identityPort;
        this.schemaValidator = schemaValidator;
        this.chronoService = chronoService;
        this.aclEvaluator = aclEvaluator;
        this.auditChainService = auditChainService;
        this.properties = properties;
        this.pdfWatermarkService = pdfWatermarkService != null ? pdfWatermarkService : new GedPdfWatermarkService();
        this.eventPublisher = eventPublisher;
    }

    public GedDocumentCoreService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDocumentLienRepository lienRepository,
            GedTypeDocumentRepository typeRepository,
            GedDossierRepository dossierRepository,
            GedAclRepository aclRepository,
            GedDossierService dossierService,
            GedBinaryStoragePort storagePort,
            GedIdentityPort identityPort,
            GedMetadataSchemaValidator schemaValidator,
            GedChronoService chronoService,
            GedAclEvaluator aclEvaluator,
            GedAuditChainService auditChainService,
            GedProperties properties,
            GedPdfWatermarkService pdfWatermarkService
    ) {
        this(documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository, aclRepository,
                dossierService, storagePort, identityPort, schemaValidator, chronoService, aclEvaluator,
                auditChainService, properties, pdfWatermarkService, null);
    }

    public GedDocumentCoreService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedDocumentLienRepository lienRepository,
            GedTypeDocumentRepository typeRepository,
            GedDossierRepository dossierRepository,
            GedAclRepository aclRepository,
            GedDossierService dossierService,
            GedBinaryStoragePort storagePort,
            GedIdentityPort identityPort,
            GedMetadataSchemaValidator schemaValidator,
            GedChronoService chronoService,
            GedAclEvaluator aclEvaluator,
            GedAuditChainService auditChainService,
            GedProperties properties
    ) {
        this(documentRepository, versionRepository, lienRepository, typeRepository, dossierRepository, aclRepository,
                dossierService, storagePort, identityPort, schemaValidator, chronoService, aclEvaluator,
                auditChainService, properties, new GedPdfWatermarkService());
    }

    public record CreateDocumentCommand(
            UUID typeDocumentId,
            String typeDocumentCode,
            UUID dossierId,
            String titre,
            String description,
            String uniteEmettriceCode,
            ConfidentialityLevel niveauConfidentialite,
            Map<String, Object> metadonnees,
            String typeCibleLien,
            String cibleIdLien,
            String roleLien,
            String commentaireVersion
    ) {
    }

    public record DocumentCreationResult(
            GedDocumentEntity document,
            GedDocumentVersionEntity versionInitiale,
            List<UUID> duplicateDocumentIds
    ) {
    }

    public record VersionDownloadHandle(
            GedDocumentEntity document,
            GedDocumentVersionEntity version,
            InputStream stream,
            long contentLength,
            boolean watermarked
    ) {
    }

    @Transactional
    public DocumentCreationResult creerDocument(
            CreateDocumentCommand cmd,
            String filename,
            InputStream fileStream,
            String clientIp
    ) {
        return creerDocumentModule(cmd, "ARCHIVE_DOCUMENT_GED", null, null, filename, fileStream, "DOCUMENT_CREATED", clientIp);
    }

    @Transactional
    public DocumentCreationResult creerDocumentAvecChrono(
            CreateDocumentCommand cmd,
            String reservedChrono,
            GedTypeDocumentEntity resolvedType,
            String filename,
            InputStream fileStream,
            String auditAction,
            String clientIp
    ) {
        if (reservedChrono == null || reservedChrono.isBlank()) {
            throw new GedValidationException("Le numéro chrono réservé est obligatoire.");
        }
        return creerDocumentModule(cmd, "ARCHIVE_DOCUMENT_GED", reservedChrono, resolvedType, filename, fileStream, auditAction, clientIp);
    }

    /**
     * Crée un document logique et sa version v0.1 pour un module GED autorisé (ex. Service Courrier GEC).
     * L'appelant doit passer la permission métier explicite exigée par ce module.
     */
    @Transactional
    public DocumentCreationResult creerDocumentModule(
            CreateDocumentCommand cmd,
            String requiredPermission,
            String reservedChrono,
            GedTypeDocumentEntity resolvedType,
            String filename,
            InputStream fileStream,
            String auditAction,
            String clientIp
    ) {
        if (requiredPermission == null || requiredPermission.isBlank()) {
            throw new GedValidationException("La permission métier du module est obligatoire.");
        }
        identityPort.requirePermission(requiredPermission);
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (cmd == null || cmd.titre() == null || cmd.titre().isBlank() || cmd.titre().length() > 300) {
            throw new GedValidationException("Le titre du document est obligatoire (max 300 caractères).");
        }

        GedTypeDocumentEntity typeDoc = resolvedType != null ? resolvedType : resolveActiveType(cmd);
        if (!typeDoc.isActif()) {
            throw new GedValidationException("Le type de document '" + typeDoc.getCode() + "' est désactivé.");
        }
        schemaValidator.validateMetadata(typeDoc.getMetadataSchema(), cmd.metadonnees());

        GedDossierEntity dossier = null;
        if (cmd.dossierId() != null) {
            dossier = dossierRepository.findByTenantIdAndId(tenantId, cmd.dossierId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dossier GED cible introuvable."));
        }

        String uniteEmettrice = resolveUniteEmettrice(cmd.uniteEmettriceCode(), actor);
        ConfidentialityLevel level = cmd.niveauConfidentialite() != null
                ? cmd.niveauConfidentialite()
                : typeDoc.getConfidentialiteDefaut();

        GedFileSecurityValidator.ValidatedFilePayload payload = GedFileSecurityValidator.validateAndBuffer(
                filename, fileStream, properties.getStorage().getMaxFileSizeMb());

        LocalDate today = LocalDate.now();
        String chrono = (reservedChrono != null && !reservedChrono.isBlank())
                ? reservedChrono.trim()
                : chronoService.nextChrono(tenantId, typeDoc, uniteEmettrice, today);

        String action = (auditAction != null && !auditAction.isBlank()) ? auditAction : "DOCUMENT_CREATED";
        return persistDocumentWithPayload(
                actor, tenantId, typeDoc, dossier, uniteEmettrice, level, cmd, chrono, payload, action, clientIp);
    }

    private DocumentCreationResult persistDocumentWithPayload(
            GedActor actor,
            String tenantId,
            GedTypeDocumentEntity typeDoc,
            GedDossierEntity dossier,
            String uniteEmettrice,
            ConfidentialityLevel level,
            CreateDocumentCommand cmd,
            String chrono,
            GedFileSecurityValidator.ValidatedFilePayload payload,
            String auditAction,
            String clientIp
    ) {
        List<UUID> duplicateDocIds = versionRepository.findBySha256Hash(payload.sha256Hex())
                .stream()
                .map(v -> v.getDocument().getId())
                .distinct()
                .toList();

        LocalDate today = LocalDate.now();
        UUID documentId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        Instant now = Instant.now();

        GedDocumentEntity document = GedDocumentEntity.builder()
                .id(documentId)
                .tenantId(tenantId)
                .numeroChrono(chrono)
                .publicSlug(null)
                .titre(cmd.titre().trim())
                .description(cmd.description())
                .typeDocument(typeDoc)
                .dossier(dossier)
                // Statut initial et exposition externe toujours forcés côté serveur (fail-closed) :
                .statutCycleVie(DocumentLifecycleStatus.BROUILLON)
                .niveauConfidentialite(level)
                .metadonnees(cmd.metadonnees())
                .versionCouranteId(null)
                .uniteEmettriceCode(uniteEmettrice)
                .auteurId(actor.userId())
                .publieExterneLe(null)
                .dateFinDua(today.plusYears(Math.max(0, typeDoc.getDuaAnnees())))
                .legalHold(false)
                .creeLe(now)
                .build();
        documentRepository.save(document);

        String objectKey = buildWorkingObjectKey(tenantId, today.getYear(), typeDoc.getCode(), documentId, 0, 1,
                versionId, payload.sanitizedFilename());
        GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                properties.getStorage().getBucketTravail(),
                objectKey,
                new ByteArrayInputStream(payload.contentBytes()),
                payload.contentBytes().length,
                payload.canonicalMimeType()
        );

        GedDocumentVersionEntity version = GedDocumentVersionEntity.builder()
                .id(versionId)
                .document(document)
                .numeroMajeur(0)
                .numeroMineur(1)
                .numeroAffiche("v0.1")
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(payload.sanitizedFilename())
                .mimeType(payload.canonicalMimeType())
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(false)
                .estSignePades(false)
                .estWormVerrouille(false)
                .statutOcr("EN_ATTENTE")
                .auteurId(actor.userId())
                .commentaireVersion(cmd.commentaireVersion())
                .creeLe(now)
                .build();
        versionRepository.save(version);

        document.setVersionCouranteId(version.getId());
        documentRepository.save(document);

        if (cmd.typeCibleLien() != null && !cmd.typeCibleLien().isBlank()
                && cmd.cibleIdLien() != null && !cmd.cibleIdLien().isBlank()) {
            String role = (cmd.roleLien() != null && !cmd.roleLien().isBlank())
                    ? cmd.roleLien().trim().toUpperCase(Locale.ROOT)
                    : "PIECE_JOINTE";
            lienRepository.save(GedDocumentLienEntity.builder()
                    .id(UUID.randomUUID())
                    .document(document)
                    .typeCible(cmd.typeCibleLien().trim().toUpperCase(Locale.ROOT))
                    .cibleId(cmd.cibleIdLien().trim())
                    .roleLien(role)
                    .creeLe(now)
                    .build());
        }

        auditChainService.record(
                tenantId,
                document.getId(),
                version.getId(),
                auditAction,
                actor.userId(),
                actor.username(),
                uniteEmettrice,
                level,
                DocumentLifecycleStatus.BROUILLON,
                false,
                true,
                clientIp,
                Map.of(
                        "chrono", chrono,
                        "typeCode", typeDoc.getCode(),
                        "sha256", stored.sha256Hex(),
                        "version", "v0.1",
                        "duplicatesCount", duplicateDocIds.size()
                )
        );

        publishIndexEvent(document.getId(), version.getId(), tenantId, true);
        return new DocumentCreationResult(document, version, duplicateDocIds);
    }

    @Transactional
    public GedDocumentVersionEntity deposerNouvelleVersion(
            UUID documentId,
            String filename,
            InputStream fileStream,
            String commentaire,
            String clientIp
    ) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (!doc.getStatutCycleVie().allowsEditing()) {
            throw new GedValidationException("Document verrouillé en lecture seule dans l'état : " + doc.getStatutCycleVie());
        }
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "DOCUMENT_VERSION_UPLOAD_DENIED", clientIp);

        GedDocumentVersionEntity latest = versionRepository.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId())
                .orElse(null);
        int nextMajor = latest != null ? latest.getNumeroMajeur() : 0;
        int nextMinor = latest != null ? latest.getNumeroMineur() + 1 : 1;
        String label = "v" + nextMajor + "." + nextMinor;

        GedFileSecurityValidator.ValidatedFilePayload payload = GedFileSecurityValidator.validateAndBuffer(
                filename, fileStream, properties.getStorage().getMaxFileSizeMb());

        UUID versionId = UUID.randomUUID();
        String objectKey = buildWorkingObjectKey(tenantId, LocalDate.now().getYear(),
                doc.getTypeDocument().getCode(), doc.getId(), nextMajor, nextMinor, versionId, payload.sanitizedFilename());
        GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                properties.getStorage().getBucketTravail(),
                objectKey,
                new ByteArrayInputStream(payload.contentBytes()),
                payload.contentBytes().length,
                payload.canonicalMimeType()
        );

        Instant now = Instant.now();
        GedDocumentVersionEntity version = GedDocumentVersionEntity.builder()
                .id(versionId)
                .document(doc)
                .numeroMajeur(nextMajor)
                .numeroMineur(nextMinor)
                .numeroAffiche(label)
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(payload.sanitizedFilename())
                .mimeType(payload.canonicalMimeType())
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(false)
                .estSignePades(false)
                .estWormVerrouille(false)
                .statutOcr("EN_ATTENTE")
                .auteurId(actor.userId())
                .commentaireVersion(commentaire)
                .creeLe(now)
                .build();
        versionRepository.save(version);

        doc.setVersionCouranteId(version.getId());
        doc.setModifieLe(now);
        documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                doc.getId(),
                version.getId(),
                "DOCUMENT_VERSION_CREATED",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("version", label, "sha256", stored.sha256Hex())
        );
        publishIndexEvent(doc.getId(), version.getId(), tenantId, true);
        return version;
    }

    @Transactional
    public GedDocumentVersionEntity restaurerVersion(
            UUID documentId,
            UUID sourceVersionId,
            String commentaire,
            String clientIp
    ) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (!doc.getStatutCycleVie().allowsEditing()) {
            throw new GedValidationException("Impossible de restaurer une version hors état éditable (" + doc.getStatutCycleVie() + ").");
        }
        requireDocumentAcl(actor, doc, GedAclRight.WRITE, "DOCUMENT_RESTORE_DENIED", clientIp);

        GedDocumentVersionEntity source = versionRepository.findByDocumentIdAndId(doc.getId(), sourceVersionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version source introuvable."));

        GedDocumentVersionEntity latest = versionRepository.findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId())
                .orElse(source);
        int nextMajor = latest.getNumeroMajeur();
        int nextMinor = latest.getNumeroMineur() + 1;
        String label = "v" + nextMajor + "." + nextMinor;

        UUID newVersionId = UUID.randomUUID();
        String safeFile = GedFileSecurityValidator.sanitizeFilename(source.getNomFichier());
        String objectKey = buildWorkingObjectKey(tenantId, LocalDate.now().getYear(),
                doc.getTypeDocument().getCode(), doc.getId(), nextMajor, nextMinor, newVersionId, safeFile);

        GedBinaryStoragePort.GedStoredObject stored;
        try (InputStream sourceStream = storagePort.openStream(source.getBucketS3(), source.getS3ObjectKey(), source.getS3VersionId())) {
            stored = storagePort.storeWorkingVersion(
                    properties.getStorage().getBucketTravail(),
                    objectKey,
                    sourceStream,
                    source.getTailleOctets(),
                    source.getMimeType()
            );
        } catch (GedValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de copier la version source lors de la restauration.", ex);
        }

        Instant now = Instant.now();
        String motif = (commentaire != null && !commentaire.isBlank())
                ? commentaire.trim()
                : "Restauration depuis " + source.getNumeroAffiche();

        GedDocumentVersionEntity restored = GedDocumentVersionEntity.builder()
                .id(newVersionId)
                .document(doc)
                .numeroMajeur(nextMajor)
                .numeroMineur(nextMinor)
                .numeroAffiche(label)
                .bucketS3(stored.bucket())
                .s3ObjectKey(stored.objectKey())
                .s3VersionId(stored.versionId())
                .nomFichier(safeFile)
                .mimeType(source.getMimeType())
                .tailleOctets(stored.sizeBytes())
                .sha256Hash(stored.sha256Hex())
                .estPdfa(false)
                .estSignePades(false)
                .estWormVerrouille(false)
                .statutOcr("EN_ATTENTE")
                .auteurId(actor.userId())
                .commentaireVersion(motif)
                .creeLe(now)
                .build();
        versionRepository.save(restored);

        doc.setVersionCouranteId(restored.getId());
        doc.setModifieLe(now);
        documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                doc.getId(),
                restored.getId(),
                "DOCUMENT_VERSION_RESTORED",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("sourceVersionId", source.getId().toString(), "sourceLabel", source.getNumeroAffiche(), "newLabel", label)
        );
        publishIndexEvent(doc.getId(), restored.getId(), tenantId, false);
        return restored;
    }

    @Transactional
    public GedDocumentEntity consulterDocument(UUID documentId, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);

        if (doc.getNiveauConfidentialite().requiresReadAudit()) {
            auditChainService.record(
                    tenantId,
                    doc.getId(),
                    doc.getVersionCouranteId(),
                    "DOCUMENT_READ",
                    actor.userId(),
                    actor.username(),
                    doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(),
                    doc.getStatutCycleVie(),
                    false,
                    true,
                    clientIp,
                    Map.of("chrono", doc.getNumeroChrono())
            );
        }
        return doc;
    }

    @Transactional(readOnly = true)
    public List<GedDocumentEntity> listerDocuments(UUID dossierId, int limit) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        int safeLimit = Math.max(1, Math.min(limit, 100));

        List<GedDocumentEntity> candidates = dossierId != null
                ? documentRepository.findByTenantIdAndDossierIdOrderByCreeLeDesc(tenantId, dossierId)
                : documentRepository.findByTenantIdOrderByCreeLeDesc(tenantId, PageRequest.of(0, safeLimit));

        return filterReadableDocuments(actor, tenantId, candidates);
    }

    @Transactional(readOnly = true)
    public List<GedDocumentVersionEntity> listerVersions(UUID documentId, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);
        return versionRepository.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId());
    }

    @Transactional
    public VersionDownloadHandle telechargerVersion(UUID documentId, UUID versionIdOrNull, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.DOWNLOAD, "DOWNLOAD_ACCESS_DENIED", clientIp);

        UUID targetVersionId = versionIdOrNull != null ? versionIdOrNull : doc.getVersionCouranteId();
        if (targetVersionId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune version disponible pour ce document.");
        }
        GedDocumentVersionEntity version = versionRepository.findByDocumentIdAndId(doc.getId(), targetVersionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version introuvable."));

        boolean applyWatermark = shouldWatermarkInternalDownload(doc, version);
        InputStream outStream;
        long outLength;
        if (applyWatermark) {
            try (InputStream rawStream = storagePort.openStream(version.getBucketS3(), version.getS3ObjectKey(), version.getS3VersionId())) {
                byte[] pdfBytes = rawStream.readAllBytes();
                String prefix = doc.getNiveauConfidentialite().requiresDynamicWatermark()
                        ? doc.getNiveauConfidentialite().name()
                        : doc.getStatutCycleVie().name();
                String wmText = prefix + " - Consulte par " + actor.username()
                        + " le " + WATERMARK_UTC.format(Instant.now()) + " - " + doc.getNumeroChrono();
                byte[] watermarkedBytes = pdfWatermarkService.applyDiagonalWatermark(pdfBytes, wmText);
                outStream = new ByteArrayInputStream(watermarkedBytes);
                outLength = watermarkedBytes.length;
            } catch (IOException ex) {
                throw new IllegalStateException("Impossible d'appliquer le filigrane de téléchargement.", ex);
            }
        } else {
            outStream = storagePort.openStream(version.getBucketS3(), version.getS3ObjectKey(), version.getS3VersionId());
            outLength = version.getTailleOctets();
        }

        auditChainService.record(
                tenantId,
                doc.getId(),
                version.getId(),
                "DOCUMENT_DOWNLOAD",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "version", version.getNumeroAffiche(),
                        "watermarkRequired", applyWatermark
                )
        );
        return new VersionDownloadHandle(doc, version, outStream, outLength, applyWatermark);
    }

    private boolean shouldWatermarkInternalDownload(GedDocumentEntity doc, GedDocumentVersionEntity version) {
        if (!properties.getEditor().isWatermarkOnView()) {
            return false;
        }
        if (!"application/pdf".equalsIgnoreCase(version.getMimeType())) {
            return false;
        }
        return doc.getNiveauConfidentialite().requiresDynamicWatermark()
                || doc.getStatutCycleVie() == DocumentLifecycleStatus.BROUILLON
                || doc.getStatutCycleVie() == DocumentLifecycleStatus.EN_REVISION;
    }

    @Transactional
    public GedDocumentLienEntity ajouterLien(UUID documentId, String typeCible, String cibleId, String roleLien, String clientIp) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        if (typeCible == null || typeCible.isBlank() || cibleId == null || cibleId.isBlank()) {
            throw new GedValidationException("typeCible et cibleId sont obligatoires pour lier un document.");
        }
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);

        String normType = typeCible.trim().toUpperCase(Locale.ROOT);
        String normCible = cibleId.trim();
        String normRole = (roleLien != null && !roleLien.isBlank()) ? roleLien.trim().toUpperCase(Locale.ROOT) : "PIECE_JOINTE";

        if (lienRepository.existsByDocumentIdAndTypeCibleAndCibleIdAndRoleLien(doc.getId(), normType, normCible, normRole)) {
            throw new GedValidationException("Ce lien métier existe déjà sur ce document.");
        }

        GedDocumentLienEntity saved = lienRepository.save(GedDocumentLienEntity.builder()
                .id(UUID.randomUUID())
                .document(doc)
                .typeCible(normType)
                .cibleId(normCible)
                .roleLien(normRole)
                .creeLe(Instant.now())
                .build());

        auditChainService.record(
                tenantId,
                doc.getId(),
                doc.getVersionCouranteId(),
                "DOCUMENT_LINK_ADDED",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("typeCible", normType, "cibleId", normCible, "roleLien", normRole)
        );
        return saved;
    }

    @Transactional(readOnly = true)
    public List<GedDocumentEntity> listerDocumentsParCible(String typeCible, String cibleId) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        if (typeCible == null || typeCible.isBlank() || cibleId == null || cibleId.isBlank()) {
            return List.of();
        }
        List<GedDocumentEntity> docs = lienRepository
                .findByTypeCibleAndCibleId(typeCible.trim().toUpperCase(Locale.ROOT), cibleId.trim())
                .stream()
                .map(GedDocumentLienEntity::getDocument)
                .filter(d -> tenantId.equals(d.getTenantId()))
                .distinct()
                .toList();
        return filterReadableDocuments(actor, tenantId, docs);
    }

    @Transactional(readOnly = true)
    public List<GedAuditEvenementEntity> listerAuditDocument(UUID documentId, int limit, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);
        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        requireDocumentAcl(actor, doc, GedAclRight.READ, "ACCESS_DENIED", clientIp);
        return auditChainService.listDocumentAudit(tenantId, doc.getId(), limit);
    }

    @Transactional
    public GedDocumentEntity publierExterne(UUID documentId, String requestedSlug, String clientIp) {
        identityPort.requirePermission("PUBLISH_PUBLIC_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        if (doc.getNiveauConfidentialite() != ConfidentialityLevel.PUBLIC_EXTERNE) {
            throw new GedValidationException("Seul un document de confidentialité PUBLIC_EXTERNE peut être publié à l'externe.");
        }
        if (!doc.getStatutCycleVie().allowsExternalExposure()) {
            throw new GedValidationException(
                    "Impossible de publier à l'externe un document dans l'état : " + doc.getStatutCycleVie());
        }
        if (doc.getVersionCouranteId() == null) {
            throw new GedValidationException("Aucune version officielle disponible pour publication externe.");
        }
        GedDocumentVersionEntity currentVersion = versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId())
                .orElseThrow(() -> new GedValidationException("Version courante introuvable."));
        if (!currentVersion.isEstPdfa()) {
            throw new GedValidationException("Seule une version officielle convertie en PDF/A-2b peut être exposée en PUBLIC_EXTERNE.");
        }

        String slug = resolveOrValidatePublicSlug(requestedSlug, doc);
        doc.setPublicSlug(slug);
        doc.setPublieExterneLe(Instant.now());
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                currentVersion.getId(),
                "DOCUMENT_PUBLIC_PUBLISHED",
                actor.userId(),
                actor.username(),
                saved.getUniteEmettriceCode(),
                saved.getNiveauConfidentialite(),
                saved.getStatutCycleVie(),
                true,
                true,
                clientIp,
                Map.of("publicSlug", slug)
        );
        publishIndexEvent(saved.getId(), currentVersion.getId(), tenantId, false);
        return saved;
    }

    @Transactional
    public GedDocumentEntity retirerPublicationExterne(UUID documentId, String clientIp) {
        identityPort.requirePermission("PUBLISH_PUBLIC_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = loadDocumentOrThrow(tenantId, documentId);
        doc.setPublieExterneLe(null);
        doc.setModifieLe(Instant.now());
        GedDocumentEntity saved = documentRepository.save(doc);

        auditChainService.record(
                tenantId,
                saved.getId(),
                saved.getVersionCouranteId(),
                "DOCUMENT_PUBLIC_UNPUBLISHED",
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
        publishIndexEvent(saved.getId(), saved.getVersionCouranteId(), tenantId, false);
        return saved;
    }

    private GedTypeDocumentEntity resolveActiveType(CreateDocumentCommand cmd) {
        GedTypeDocumentEntity type;
        if (cmd.typeDocumentId() != null) {
            type = typeRepository.findById(cmd.typeDocumentId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));
        } else if (cmd.typeDocumentCode() != null && !cmd.typeDocumentCode().isBlank()) {
            type = typeRepository.findByCodeIgnoreCase(cmd.typeDocumentCode().trim())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Type de document introuvable."));
        } else {
            throw new GedValidationException("typeDocumentId ou typeDocumentCode est obligatoire.");
        }
        if (!type.isActif()) {
            throw new GedValidationException("Le type de document '" + type.getCode() + "' est désactivé.");
        }
        return type;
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

    public boolean hasDocumentRight(GedActor actor, GedDocumentEntity doc, GedAclRight right) {
        if (actor == null || doc == null || right == null) {
            return false;
        }
        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(doc.getTenantId(), doc.getDossier());
        List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
        return aclEvaluator.isAllowed(actor, doc, ancestors, acls, right, Instant.now());
    }

    public void enforceDocumentRight(
            GedActor actor,
            GedDocumentEntity doc,
            GedAclRight right,
            String deniedAction,
            String clientIp
    ) {
        requireDocumentAcl(actor, doc, right, deniedAction, clientIp);
    }

    public String resolveTenantForActor(GedActor actor) {
        return resolveTenant(actor);
    }

    private void publishIndexEvent(UUID documentId, UUID versionId, String tenantId, boolean runOcr) {
        if (eventPublisher != null && documentId != null) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(documentId, versionId, tenantId, runOcr, false));
        }
    }

    private List<GedDocumentEntity> filterReadableDocuments(GedActor actor, String tenantId, List<GedDocumentEntity> docs) {
        Instant now = Instant.now();
        List<GedDocumentEntity> visible = new ArrayList<>();
        for (GedDocumentEntity doc : docs) {
            List<GedDossierEntity> ancestors = dossierService.getAncestorChain(tenantId, doc.getDossier());
            List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
            if (aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.READ, now)) {
                visible.add(doc);
            }
        }
        return visible;
    }

    private List<GedAclEntity> collectApplicableAcls(UUID documentId, List<GedDossierEntity> ancestors) {
        List<GedAclEntity> combined = new ArrayList<>(aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, documentId));
        if (ancestors != null && !ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            combined.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }
        return combined;
    }

    private String resolveOrValidatePublicSlug(String requestedSlug, GedDocumentEntity doc) {
        String candidate;
        if (requestedSlug != null && !requestedSlug.isBlank()) {
            candidate = requestedSlug.trim().toLowerCase(Locale.ROOT);
        } else if (doc.getPublicSlug() != null && !doc.getPublicSlug().isBlank()) {
            candidate = doc.getPublicSlug();
        } else {
            String base = doc.getNumeroChrono().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                    .replaceAll("^-+|-+$", "");
            if (base.length() < 4) {
                base = "pub-" + base;
            }
            if (base.length() > 100) {
                base = base.substring(0, 100);
            }
            candidate = base + "-" + doc.getId().toString().substring(0, 8);
        }
        if (!SLUG_PATTERN.matcher(candidate).matches()) {
            throw new GedValidationException("Slug public invalide (attendu : 4 à 121 caractères a-z, 0-9, -).");
        }
        if (!candidate.equals(doc.getPublicSlug()) && documentRepository.existsByPublicSlug(candidate)) {
            throw new GedValidationException("Ce slug public est déjà attribué : " + candidate);
        }
        return candidate;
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

    private static String resolveUniteEmettrice(String requestedUnite, GedActor actor) {
        if (requestedUnite != null && !requestedUnite.isBlank()) {
            return requestedUnite.trim().toUpperCase(Locale.ROOT);
        }
        if (!actor.unitCodes().isEmpty()) {
            return actor.unitCodes().iterator().next();
        }
        return "GEN";
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }
}
