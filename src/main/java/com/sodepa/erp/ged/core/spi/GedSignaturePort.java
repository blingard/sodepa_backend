package com.sodepa.erp.ged.core.spi;

import java.io.InputStream;
import java.time.Instant;
import java.util.UUID;

/**
 * Port SPI de signature cryptographique PAdES et de vérification d'authenticité.
 */
public interface GedSignaturePort {

    GedSignedPdfResult signPdf(GedSignatureCommand command);

    GedSignatureVerification verifySignedPdf(InputStream pdfContent);

    record GedSignatureCommand(
            UUID documentId,
            UUID versionId,
            String numeroChrono,
            String signerUserId,
            String signerDisplayName,
            String signerFunction,
            String verificationUrl,
            byte[] pdfBytes
    ) {
    }

    record GedSignedPdfResult(
            byte[] signedPdfBytes,
            String signatureFingerprintSha256,
            String certificateSubject,
            String verificationCode,
            Instant signedAt
    ) {
    }

    record GedSignatureVerification(
            boolean valid,
            boolean intact,
            String signerSubject,
            Instant signedAt,
            String message
    ) {
    }
}
