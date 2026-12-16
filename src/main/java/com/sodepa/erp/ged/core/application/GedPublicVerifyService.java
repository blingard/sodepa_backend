package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.PublicVerifyCertificateResponse;
import com.sodepa.erp.ged.core.spi.GedBinaryStoragePort;
import com.sodepa.erp.ged.core.spi.GedSignaturePort;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Service public (sans authentification) de vérification d'authenticité d'un document signé PAdES
 * à partir du code embarqué dans le QR Code.
 * <p>
 * Politique fail-closed anti-énumération : renvoie {@code 404 NOT_FOUND} si la fonctionnalité est
 * désactivée, si le code est inconnu/malformé, ou si le document n'a pas atteint un état final scellé.
 * Ne divulgue jamais le titre ni le contenu des documents non {@code PUBLIC_EXTERNE}.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedPublicVerifyService {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
    private static final Set<DocumentLifecycleStatus> VERIFIABLE_STATUSES = Set.of(
            DocumentLifecycleStatus.VALIDE_PUBLIE,
            DocumentLifecycleStatus.ARCHIVE_PROBANT,
            DocumentLifecycleStatus.OBSOLETE
    );

    private final GedProperties properties;
    private final GedDocumentVersionRepository versionRepository;
    private final GedBinaryStoragePort storagePort;
    private final GedSignaturePort signaturePort;
    private final GedAuditChainService auditChainService;

    @Transactional
    public PublicVerifyCertificateResponse verifyByCode(String rawCode, String clientIp) {
        if (!properties.getSignature().isPublicVerifyEnabled()) {
            throw neutralNotFound();
        }
        if (rawCode == null || !CODE_PATTERN.matcher(rawCode.trim()).matches()) {
            throw neutralNotFound();
        }
        String code = rawCode.trim();

        GedDocumentVersionEntity version = versionRepository.findByCodeVerification(code)
                .orElseThrow(GedPublicVerifyService::neutralNotFound);

        GedDocumentEntity doc = version.getDocument();
        if (doc == null || !version.isEstSignePades() || !VERIFIABLE_STATUSES.contains(doc.getStatutCycleVie())) {
            throw neutralNotFound();
        }

        byte[] binary = readVersionBytes(version);
        String liveSha256 = sha256Hex(binary);
        boolean shaMatches = liveSha256.equalsIgnoreCase(version.getSha256Hash());
        GedSignaturePort.GedSignatureVerification cryptoCheck = signaturePort.verifySignedPdf(
                new ByteArrayInputStream(binary));

        boolean intactAndValid = shaMatches && cryptoCheck.valid() && cryptoCheck.intact();
        boolean isPublicExternePublished = doc.getNiveauConfidentialite() == ConfidentialityLevel.PUBLIC_EXTERNE
                && doc.getPublieExterneLe() != null
                && doc.getStatutCycleVie().allowsExternalExposure();

        String publicTitle = isPublicExternePublished ? doc.getTitre() : null;
        String publicSlug = isPublicExternePublished ? doc.getPublicSlug() : null;
        String detail = buildStatusMessage(intactAndValid, doc.getStatutCycleVie(), cryptoCheck.message());

        auditChainService.record(
                doc.getTenantId(),
                doc.getId(),
                version.getId(),
                "PUBLIC_SIGNATURE_VERIFY",
                "ANONYMOUS",
                "ANONYMOUS",
                doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                isPublicExternePublished,
                intactAndValid,
                clientIp,
                Map.of(
                        "codeVerification", code,
                        "intactAndValid", intactAndValid
                )
        );

        return new PublicVerifyCertificateResponse(
                intactAndValid && doc.getStatutCycleVie() != DocumentLifecycleStatus.OBSOLETE,
                intactAndValid,
                version.isEstWormVerrouille(),
                version.isEstPdfa(),
                version.getCodeVerification(),
                doc.getNumeroChrono(),
                doc.getTypeDocument() != null ? doc.getTypeDocument().getCode() : null,
                doc.getTypeDocument() != null ? doc.getTypeDocument().getLibelle() : null,
                doc.getStatutCycleVie().name(),
                version.getNumeroAffiche(),
                version.getSignataireNom(),
                version.getSigneLe(),
                cryptoCheck.signerSubject() != null ? cryptoCheck.signerSubject() : version.getSignatureCertificatSujet(),
                version.getSha256Hash(),
                publicTitle,
                publicSlug,
                detail
        );
    }

    private byte[] readVersionBytes(GedDocumentVersionEntity version) {
        try (InputStream in = storagePort.openStream(
                version.getBucketS3(), version.getS3ObjectKey(), version.getS3VersionId())) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible de lire la version signée pour vérification.", ex);
        }
    }

    private static String buildStatusMessage(boolean intact, DocumentLifecycleStatus status, String cryptoMsg) {
        if (!intact) {
            return "Alerte intégrité : le document ou sa signature cryptographique PAdES ne correspond pas.";
        }
        if (status == DocumentLifecycleStatus.OBSOLETE) {
            return "Document authentique mais marqué OBSOLÈTE (remplacé ou abrogé).";
        }
        return cryptoMsg != null ? cryptoMsg : "Document authentique et signature PAdES valide.";
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }

    private static ResponseStatusException neutralNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Certificat de vérification introuvable.");
    }
}
