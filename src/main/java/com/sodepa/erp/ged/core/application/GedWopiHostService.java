package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Service hôte MS-WOPI desservant Collabora Online ({@code CheckFileInfo}, {@code GetFile},
 * {@code PutFile} et verrous WOPI) avec versioning intelligent et validation binaire stricte.
 */
@Service
@RequiredArgsConstructor
public class GedWopiHostService {

    private static final String AUTOSAVE_PREFIX = "[AUTOSAVE]";

    private final GedProperties properties;
    private final GedWopiTokenService tokenService;
    private final GedWopiProofValidator proofValidator;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedLockService lockService;
    private final GedBinaryStoragePort storagePort;
    private final GedAuditChainService auditChainService;

    public record WopiFileDownload(
            GedDocumentVersionEntity version,
            InputStream stream
    ) {
    }

    public record WopiPutResult(
            boolean conflict,
            String currentLockToken,
            GedDocumentVersionEntity savedVersion
    ) {
    }

    @Transactional(readOnly = true)
    public Map<String, Object> checkFileInfo(
            UUID fileId,
            String accessToken,
            String fullRequestUrl,
            String wopiProof,
            String wopiProofOld,
            String wopiTimestamp
    ) {
        ensureCollaboraEnabled();
        proofValidator.validateOrThrow(accessToken, fullRequestUrl, wopiProof, wopiProofOld, wopiTimestamp);
        GedWopiTokenService.WopiTokenClaims claims = tokenService.verifyToken(accessToken, fileId);

        GedDocumentEntity doc = loadDocument(claims.tenantId(), fileId);
        GedDocumentVersionEntity currentVersion = loadCurrentVersion(doc);

        boolean canWriteEffective = claims.canWrite() && doc.getStatutCycleVie().allowsEditing();
        boolean veryConfidential = doc.getNiveauConfidentialite() == ConfidentialityLevel.TRES_CONFIDENTIEL;
        String watermark = GedCollaboraSessionService.computeWatermarkText(properties, doc, claims.username(), Instant.now());

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("BaseFileName", currentVersion.getNomFichier());
        info.put("OwnerId", doc.getAuteurId());
        info.put("Size", currentVersion.getTailleOctets());
        info.put("UserId", claims.userId());
        info.put("UserFriendlyName", claims.displayName());
        info.put("Version", currentVersion.getNumeroAffiche());
        info.put("LastModifiedTime", (currentVersion.getCreeLe() != null ? currentVersion.getCreeLe() : Instant.now()).toString());
        info.put("UserCanWrite", canWriteEffective);
        info.put("ReadOnly", !canWriteEffective);
        info.put("SupportsLocks", true);
        info.put("SupportsGetLock", true);
        info.put("SupportsUpdate", true);
        info.put("UserCanNotWriteRelative", true);
        info.put("HideUserList", true);
        info.put("DisablePrint", veryConfidential);
        info.put("DisableExport", veryConfidential);
        info.put("DisableCopy", veryConfidential);
        if (watermark != null && !watermark.isBlank()) {
            info.put("WatermarkText", watermark);
        }
        return info;
    }

    @Transactional
    public GedLockService.WopiLockResult handleLockOperation(
            UUID fileId,
            String accessToken,
            String fullRequestUrl,
            String wopiProof,
            String wopiProofOld,
            String wopiTimestamp,
            String wopiOverride,
            String wopiLockHeader,
            String wopiOldLockHeader,
            String clientIp
    ) {
        ensureCollaboraEnabled();
        proofValidator.validateOrThrow(accessToken, fullRequestUrl, wopiProof, wopiProofOld, wopiTimestamp);
        GedWopiTokenService.WopiTokenClaims claims = tokenService.verifyToken(accessToken, fileId);
        GedDocumentEntity doc = loadDocument(claims.tenantId(), fileId);

        if (wopiOverride == null || wopiOverride.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "En-tête X-WOPI-Override manquant.");
        }

        String op = wopiOverride.trim().toUpperCase(Locale.ROOT);
        if ("GET_LOCK".equals(op)) {
            return new GedLockService.WopiLockResult(false, lockService.wopiGetLock(doc.getId()), null);
        }

        if (!claims.canWrite() || !doc.getStatutCycleVie().allowsEditing()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Session WOPI en lecture seule.");
        }

        try {
            return switch (op) {
                case "LOCK" -> lockService.wopiLock(doc.getId(), wopiLockHeader, wopiOldLockHeader,
                        claims.userId(), claims.displayName(), claims.sessionLockToken(), clientIp);
                case "REFRESH_LOCK" -> lockService.wopiRefreshLock(doc.getId(), wopiLockHeader);
                case "UNLOCK_AND_RELOCK" -> lockService.wopiUnlockAndRelock(doc.getId(), wopiOldLockHeader,
                        wopiLockHeader, claims.userId(), claims.displayName());
                case "UNLOCK" -> lockService.wopiUnlock(doc.getId(), wopiLockHeader, claims.userId(), clientIp);
                default -> throw new ResponseStatusException(HttpStatus.NOT_IMPLEMENTED,
                        "Opération WOPI non supportée : " + op);
            };
        } catch (GedValidationException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    @Transactional(readOnly = true)
    public WopiFileDownload getFile(
            UUID fileId,
            String accessToken,
            String fullRequestUrl,
            String wopiProof,
            String wopiProofOld,
            String wopiTimestamp
    ) {
        ensureCollaboraEnabled();
        proofValidator.validateOrThrow(accessToken, fullRequestUrl, wopiProof, wopiProofOld, wopiTimestamp);
        GedWopiTokenService.WopiTokenClaims claims = tokenService.verifyToken(accessToken, fileId);

        GedDocumentEntity doc = loadDocument(claims.tenantId(), fileId);
        GedDocumentVersionEntity currentVersion = loadCurrentVersion(doc);
        InputStream stream = storagePort.openStream(
                currentVersion.getBucketS3(),
                currentVersion.getS3ObjectKey(),
                currentVersion.getS3VersionId()
        );
        return new WopiFileDownload(currentVersion, stream);
    }

    @Transactional
    public WopiPutResult putFile(
            UUID fileId,
            String accessToken,
            String fullRequestUrl,
            String wopiProof,
            String wopiProofOld,
            String wopiTimestamp,
            String wopiLockHeader,
            boolean isAutosave,
            InputStream bodyStream,
            String clientIp
    ) {
        ensureCollaboraEnabled();
        proofValidator.validateOrThrow(accessToken, fullRequestUrl, wopiProof, wopiProofOld, wopiTimestamp);
        GedWopiTokenService.WopiTokenClaims claims = tokenService.verifyToken(accessToken, fileId);

        GedDocumentEntity doc = loadDocument(claims.tenantId(), fileId);
        if (!claims.canWrite() || !doc.getStatutCycleVie().allowsEditing()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Écriture interdite : session en lecture seule ou statut immuable.");
        }

        GedDocumentVersionEntity currentVersion = loadCurrentVersion(doc);
        GedLockService.WopiLockResult lockCheck = lockService.verifyLockForWopiWrite(
                doc.getId(), wopiLockHeader, claims.userId(), claims.sessionLockToken(), currentVersion.getTailleOctets());
        if (lockCheck.conflict()) {
            return new WopiPutResult(true, lockCheck.currentLockToken(), null);
        }

        GedFileSecurityValidator.ValidatedFilePayload payload;
        try {
            payload = GedFileSecurityValidator.validateAndBuffer(
                    currentVersion.getNomFichier(),
                    bodyStream,
                    properties.getStorage().getMaxFileSizeMb()
            );
        } catch (GedValidationException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }

        GedDocumentVersionEntity latest = versionRepository
                .findFirstByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId())
                .orElse(currentVersion);

        Instant now = Instant.now();
        boolean canUpdateAutosaveInPlace = isAutosave
                && latest.getNumeroMajeur() == 0
                && claims.userId().equals(latest.getAuteurId())
                && latest.getCommentaireVersion() != null
                && latest.getCommentaireVersion().startsWith(AUTOSAVE_PREFIX);

        GedDocumentVersionEntity savedVersion;
        if (canUpdateAutosaveInPlace) {
            String objectKey = buildWorkingKey(doc.getTenantId(), doc.getTypeDocument().getCode(), doc.getId(),
                    latest.getNumeroMajeur(), latest.getNumeroMineur(), UUID.randomUUID(), payload.sanitizedFilename());
            GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                    properties.getStorage().getBucketTravail(),
                    objectKey,
                    new ByteArrayInputStream(payload.contentBytes()),
                    payload.contentBytes().length,
                    payload.canonicalMimeType()
            );
            latest.setBucketS3(stored.bucket());
            latest.setS3ObjectKey(stored.objectKey());
            latest.setS3VersionId(stored.versionId());
            latest.setMimeType(payload.canonicalMimeType());
            latest.setTailleOctets(stored.sizeBytes());
            latest.setSha256Hash(stored.sha256Hex());
            latest.setStatutOcr("EN_ATTENTE");
            latest.setCreeLe(now);
            savedVersion = versionRepository.saveAndFlush(latest);

            doc.setVersionCouranteId(savedVersion.getId());
            doc.setModifieLe(now);
            documentRepository.save(doc);
        } else {
            int nextMajor = latest.getNumeroMajeur();
            int nextMinor = latest.getNumeroMineur() + 1;
            String label = "v" + nextMajor + "." + nextMinor;
            UUID versionId = UUID.randomUUID();
            String objectKey = buildWorkingKey(doc.getTenantId(), doc.getTypeDocument().getCode(), doc.getId(),
                    nextMajor, nextMinor, versionId, payload.sanitizedFilename());

            GedBinaryStoragePort.GedStoredObject stored = storagePort.storeWorkingVersion(
                    properties.getStorage().getBucketTravail(),
                    objectKey,
                    new ByteArrayInputStream(payload.contentBytes()),
                    payload.contentBytes().length,
                    payload.canonicalMimeType()
            );

            String comment = isAutosave
                    ? AUTOSAVE_PREFIX + " Enregistrement automatique Collabora Online"
                    : "Modification Collabora Online";

            GedDocumentVersionEntity newVersion = GedDocumentVersionEntity.builder()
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
                    .auteurId(claims.userId())
                    .commentaireVersion(comment)
                    .creeLe(now)
                    .build();
            savedVersion = versionRepository.saveAndFlush(newVersion);

            doc.setVersionCouranteId(savedVersion.getId());
            doc.setModifieLe(now);
            documentRepository.save(doc);

            auditChainService.record(
                    doc.getTenantId(), doc.getId(), savedVersion.getId(), "DOCUMENT_VERSION_CREATED_WOPI",
                    claims.userId(), claims.username(), doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                    Map.of("version", label, "sha256", stored.sha256Hex(), "autosave", isAutosave)
            );
        }

        return new WopiPutResult(false, lockCheck.currentLockToken(), savedVersion);
    }

    private void ensureCollaboraEnabled() {
        if (properties.getEditor().getProvider() != GedProperties.EditorProvider.COLLABORA) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Hôte WOPI Collabora désactivé.");
        }
    }

    private GedDocumentEntity loadDocument(String tenantId, UUID documentId) {
        String resolvedTenant = (tenantId == null || tenantId.isBlank())
                ? properties.getMultiTenant().getDefaultTenantId()
                : tenantId;
        return documentRepository.findByTenantIdAndId(resolvedTenant, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
    }

    private GedDocumentVersionEntity loadCurrentVersion(GedDocumentEntity doc) {
        if (doc.getVersionCouranteId() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Aucune version disponible pour ce document.");
        }
        return versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version courante introuvable."));
    }

    private static String buildWorkingKey(
            String tenantId,
            String typeCode,
            UUID documentId,
            int maj,
            int min,
            UUID uniqueId,
            String filename
    ) {
        int year = LocalDate.now().getYear();
        return GedFileSecurityValidator.sanitizeObjectKey(
                tenantId + "/" + year + "/" + typeCode + "/" + documentId + "/v" + maj + "." + min + "_" + uniqueId + "_" + filename
        );
    }
}
