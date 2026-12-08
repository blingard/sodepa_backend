package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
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

import java.io.InputStream;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Service dédié au portail public externe ({@code PUBLIC_EXTERNE}).
 * <p>
 * Applique une politique strictement fail-closed anti-énumération : renvoie systématiquement
 * un statut neutre {@code 404 NOT_FOUND} si le portail est désactivé, si le document n'est pas
 * {@code PUBLIC_EXTERNE}, s'il n'est pas validé/archivé, ou si la version courante n'est pas PDF/A-2b.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedPublicPortalService {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{3,120}$");

    private final GedProperties properties;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedBinaryStoragePort storagePort;
    private final GedAuditChainService auditChainService;

    public record PublicDocumentSummary(
            String publicSlug,
            String numeroChrono,
            String titre,
            String description,
            String typeCode,
            String typeLibelle,
            String statutCycleVie,
            Instant publieExterneLe,
            String nomFichierPdf,
            String sha256Hash,
            long tailleOctets,
            boolean estSignePades
    ) {
    }

    public record PublicPdfDownload(
            String filename,
            String contentType,
            long tailleOctets,
            InputStream stream
    ) {
    }

    @Transactional
    public PublicDocumentSummary getPublicSummary(String publicSlug, String clientIp) {
        ResolvedPublicDocument resolved = resolveVerifiedPublicDocument(publicSlug);
        GedDocumentEntity doc = resolved.document();
        GedDocumentVersionEntity version = resolved.version();

        auditChainService.record(
                doc.getTenantId(),
                doc.getId(),
                version.getId(),
                "PUBLIC_VIEW",
                "ANONYMOUS",
                "ANONYMOUS",
                doc.getUniteEmettriceCode(),
                ConfidentialityLevel.PUBLIC_EXTERNE,
                doc.getStatutCycleVie(),
                true,
                true,
                clientIp,
                Map.of("publicSlug", doc.getPublicSlug())
        );

        return new PublicDocumentSummary(
                doc.getPublicSlug(),
                doc.getNumeroChrono(),
                doc.getTitre(),
                doc.getDescription(),
                doc.getTypeDocument().getCode(),
                doc.getTypeDocument().getLibelle(),
                doc.getStatutCycleVie().name(),
                doc.getPublieExterneLe(),
                version.getNomFichier(),
                version.getSha256Hash(),
                version.getTailleOctets(),
                version.isEstSignePades()
        );
    }

    @Transactional
    public PublicPdfDownload downloadOfficialPdfa(String publicSlug, String clientIp) {
        ResolvedPublicDocument resolved = resolveVerifiedPublicDocument(publicSlug);
        GedDocumentEntity doc = resolved.document();
        GedDocumentVersionEntity version = resolved.version();

        InputStream stream = storagePort.openStream(
                version.getBucketS3(),
                version.getS3ObjectKey(),
                version.getS3VersionId()
        );

        auditChainService.record(
                doc.getTenantId(),
                doc.getId(),
                version.getId(),
                "PUBLIC_DOWNLOAD",
                "ANONYMOUS",
                "ANONYMOUS",
                doc.getUniteEmettriceCode(),
                ConfidentialityLevel.PUBLIC_EXTERNE,
                doc.getStatutCycleVie(),
                true,
                true,
                clientIp,
                Map.of("publicSlug", doc.getPublicSlug(), "sha256", version.getSha256Hash())
        );

        String safePdfName = GedFileSecurityValidator.sanitizeFilename(version.getNomFichier());
        if (!safePdfName.toLowerCase().endsWith(".pdf")) {
            safePdfName = doc.getPublicSlug() + ".pdf";
        }
        return new PublicPdfDownload(safePdfName, "application/pdf", version.getTailleOctets(), stream);
    }

    private ResolvedPublicDocument resolveVerifiedPublicDocument(String rawSlug) {
        if (!properties.getPublicPortal().isEnabled()) {
            throw neutralNotFound();
        }
        if (rawSlug == null || !SLUG_PATTERN.matcher(rawSlug.trim()).matches()) {
            throw neutralNotFound();
        }
        GedDocumentEntity doc = documentRepository.findByPublicSlug(rawSlug.trim())
                .orElseThrow(GedPublicPortalService::neutralNotFound);

        if (doc.getNiveauConfidentialite() != ConfidentialityLevel.PUBLIC_EXTERNE
                || !doc.getStatutCycleVie().allowsExternalExposure()
                || doc.getPublieExterneLe() == null
                || doc.getVersionCouranteId() == null) {
            throw neutralNotFound();
        }

        GedDocumentVersionEntity version = versionRepository
                .findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId())
                .orElseThrow(GedPublicPortalService::neutralNotFound);

        if (!version.isEstPdfa() || !"application/pdf".equalsIgnoreCase(version.getMimeType())) {
            throw neutralNotFound();
        }
        return new ResolvedPublicDocument(doc, version);
    }

    private static ResponseStatusException neutralNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ressource publique introuvable.");
    }

    private record ResolvedPublicDocument(
            GedDocumentEntity document,
            GedDocumentVersionEntity version
    ) {
    }
}
