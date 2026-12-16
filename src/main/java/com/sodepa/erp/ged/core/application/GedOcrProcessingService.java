package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrateur du traitement OCR / extraction de texte sur les versions documentaires GED
 * et de l'indexation consécutive dans le moteur de recherche.
 */
@Service
@Slf4j
public class GedOcrProcessingService {

    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedBinaryStoragePort storagePort;
    private final GedTextExtractorService textExtractorService;
    private final GedSearchService searchService;
    private final GedDocumentCoreService documentCoreService;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GedOcrProcessingService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedBinaryStoragePort storagePort,
            GedTextExtractorService textExtractorService,
            GedSearchService searchService,
            GedDocumentCoreService documentCoreService,
            GedIdentityPort identityPort,
            GedAuditChainService auditChainService,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.documentRepository = documentRepository;
        this.versionRepository = versionRepository;
        this.storagePort = storagePort;
        this.textExtractorService = textExtractorService;
        this.searchService = searchService;
        this.documentCoreService = documentCoreService;
        this.identityPort = identityPort;
        this.auditChainService = auditChainService;
        this.eventPublisher = eventPublisher;
    }

    public GedOcrProcessingService(
            GedDocumentRepository documentRepository,
            GedDocumentVersionRepository versionRepository,
            GedBinaryStoragePort storagePort,
            GedTextExtractorService textExtractorService,
            GedSearchService searchService,
            GedDocumentCoreService documentCoreService,
            GedIdentityPort identityPort,
            GedAuditChainService auditChainService
    ) {
        this(documentRepository, versionRepository, storagePort, textExtractorService,
                searchService, documentCoreService, identityPort, auditChainService, null);
    }

    public record OcrVersionStatusResponse(
            UUID versionId,
            String numeroAffiche,
            String nomFichier,
            String statutOcr,
            String texteExtraitRef,
            String ocrErreur,
            Instant ocrTraiteLe
    ) {
    }

    @Transactional
    public void processVersionOcr(UUID documentId, UUID versionId) {
        if (documentId == null) {
            return;
        }
        GedDocumentEntity doc = documentRepository.findById(documentId).orElse(null);
        if (doc == null) {
            searchService.deleteDocumentFromIndex(documentId);
            return;
        }
        UUID targetVersionId = versionId != null ? versionId : doc.getVersionCouranteId();
        if (targetVersionId == null) {
            searchService.indexDocumentById(documentId);
            return;
        }
        GedDocumentVersionEntity version = versionRepository.findByDocumentIdAndId(documentId, targetVersionId)
                .orElse(null);
        if (version == null) {
            searchService.indexDocumentById(documentId);
            return;
        }

        if (version.getMimeType() != null && version.getMimeType().startsWith("video/")) {
            // Rien à lire dans une vidéo, et elle ne tiendrait pas en mémoire.
            version.setStatutOcr("NON_REQUIS");
            versionRepository.save(version);
            searchService.indexDocumentById(documentId);
            return;
        }

        version.setStatutOcr("EN_COURS");
        version.setOcrErreur(null);
        versionRepository.save(version);

        try (InputStream stream = storagePort.openStream(
                version.getBucketS3(), version.getS3ObjectKey(), version.getS3VersionId())) {
            byte[] bytes = stream.readAllBytes();
            GedTextExtractorService.ExtractionResult res = textExtractorService.extractText(
                    bytes, version.getNomFichier(), version.getMimeType());

            String fullText = res.text() != null ? res.text() : "";
            version.setTexteExtrait(fullText);
            version.setTexteExtraitRef(buildPreviewRef(fullText));
            version.setStatutOcr(res.statutOcr());
            version.setOcrErreur(null);
            version.setOcrTraiteLe(Instant.now());
            versionRepository.save(version);

            auditChainService.record(
                    doc.getTenantId(),
                    doc.getId(),
                    version.getId(),
                    "DOCUMENT_OCR_COMPLETED",
                    "SYSTEM_OCR",
                    "SYSTEM_OCR",
                    doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(),
                    doc.getStatutCycleVie(),
                    false,
                    true,
                    null,
                    Map.of(
                            "statutOcr", res.statutOcr(),
                            "usedOcr", res.usedOcr(),
                            "extractedChars", fullText.length()
                    )
            );
        } catch (Exception ex) {
            String errMsg = truncateError(ex.getMessage());
            version.setStatutOcr("ECHEC");
            version.setOcrErreur(errMsg);
            version.setOcrTraiteLe(Instant.now());
            versionRepository.save(version);
            log.warn("[GED-OCR] Extraction/OCR échouée pour doc={} version={} : {}",
                    documentId, targetVersionId, errMsg);

            auditChainService.record(
                    doc.getTenantId(),
                    doc.getId(),
                    version.getId(),
                    "DOCUMENT_OCR_FAILED",
                    "SYSTEM_OCR",
                    "SYSTEM_OCR",
                    doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(),
                    doc.getStatutCycleVie(),
                    false,
                    false,
                    null,
                    Map.of("error", errMsg)
            );
        }

        // Indexer systématiquement après traitement (même si OCR en échec, les métadonnées restent indexées)
        searchService.indexDocumentById(documentId);
    }

    @Transactional(readOnly = true)
    public List<OcrVersionStatusResponse> getDocumentOcrStatus(UUID documentId, String clientIp) {
        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "DOCUMENT_OCR_STATUS_DENIED", clientIp);

        return versionRepository.findByDocumentIdOrderByNumeroMajeurDescNumeroMineurDesc(doc.getId())
                .stream()
                .map(v -> new OcrVersionStatusResponse(
                        v.getId(),
                        v.getNumeroAffiche(),
                        v.getNomFichier(),
                        v.getStatutOcr(),
                        v.getTexteExtraitRef(),
                        v.getOcrErreur(),
                        v.getOcrTraiteLe()
                ))
                .toList();
    }

    @Transactional
    public OcrVersionStatusResponse retriggerOcr(
            UUID documentId,
            UUID versionId,
            boolean sync,
            String clientIp
    ) {
        identityPort.requirePermission("ARCHIVE_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = documentCoreService.resolveTenantForActor(actor);

        GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "DOCUMENT_OCR_RETRIGGER_DENIED", clientIp);

        GedDocumentVersionEntity version = versionRepository.findByDocumentIdAndId(doc.getId(), versionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version GED introuvable."));

        version.setStatutOcr("EN_ATTENTE");
        version.setOcrErreur(null);
        versionRepository.save(version);

        auditChainService.record(
                tenantId,
                doc.getId(),
                version.getId(),
                "DOCUMENT_OCR_RETRIGGERED",
                actor.userId(),
                actor.username(),
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("sync", sync)
        );

        if (sync || eventPublisher == null) {
            processVersionOcr(doc.getId(), version.getId());
        } else {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(
                    doc.getId(), version.getId(), tenantId, true, false));
        }

        GedDocumentVersionEntity refreshed = versionRepository.findByDocumentIdAndId(doc.getId(), version.getId())
                .orElse(version);
        return new OcrVersionStatusResponse(
                refreshed.getId(),
                refreshed.getNumeroAffiche(),
                refreshed.getNomFichier(),
                refreshed.getStatutOcr(),
                refreshed.getTexteExtraitRef(),
                refreshed.getOcrErreur(),
                refreshed.getOcrTraiteLe()
        );
    }

    private static String buildPreviewRef(String fullText) {
        if (fullText == null || fullText.isBlank()) {
            return null;
        }
        String compact = fullText.replaceAll("\\s+", " ").trim();
        return compact.length() <= 240 ? compact : compact.substring(0, 237) + "...";
    }

    private static String truncateError(String raw) {
        if (raw == null || raw.isBlank()) {
            return "Erreur OCR inconnue";
        }
        String trimmed = raw.trim();
        return trimmed.length() <= 500 ? trimmed : trimmed.substring(0, 497) + "...";
    }
}
