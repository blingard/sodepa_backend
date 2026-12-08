package com.sodepa.erp.ged.core.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.ged.core.config.GedProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Émission et vérification fail-closed de jetons WOPI courts signés en HMAC-SHA256.
 * <p>
 * Aucun secret par défaut n'est toléré : un secret absent ou inférieur à 32 octets UTF-8
 * bloque l'ouverture de session Collabora et toute requête WOPI.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedWopiTokenService {

    private static final String HMAC_ALG = "HmacSHA256";
    private static final int MIN_SECRET_BYTES = 32;
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder URL_DECODER = Base64.getUrlDecoder();

    private final GedProperties properties;
    private final ObjectMapper objectMapper;

    public record WopiTokenClaims(
            UUID documentId,
            String tenantId,
            String userId,
            String username,
            String displayName,
            boolean canWrite,
            String sessionLockToken,
            Instant expiresAt
    ) {
    }

    private record WirePayload(
            UUID documentId,
            String tenantId,
            String userId,
            String username,
            String displayName,
            boolean canWrite,
            String sessionLockToken,
            long expiresAtEpochMillis
    ) {
    }

    public String issueToken(WopiTokenClaims claims) {
        if (claims == null || claims.documentId() == null || claims.userId() == null || claims.expiresAt() == null) {
            throw new IllegalArgumentException("Claims WOPI incomplètes.");
        }
        byte[] secretBytes = requireValidSecret(HttpStatus.SERVICE_UNAVAILABLE,
                "Secret WOPI absent ou trop faible (>= 32 octets UTF-8 requis).");
        try {
            WirePayload payload = new WirePayload(
                    claims.documentId(),
                    claims.tenantId(),
                    claims.userId(),
                    claims.username(),
                    claims.displayName(),
                    claims.canWrite(),
                    claims.sessionLockToken(),
                    claims.expiresAt().toEpochMilli()
            );
            byte[] jsonBytes = objectMapper.writeValueAsBytes(payload);
            String payloadB64 = URL_ENCODER.encodeToString(jsonBytes);
            byte[] signature = hmacSha256(payloadB64.getBytes(StandardCharsets.US_ASCII), secretBytes);
            return payloadB64 + "." + URL_ENCODER.encodeToString(signature);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de signer le jeton WOPI.", ex);
        }
    }

    public WopiTokenClaims verifyToken(String rawToken, UUID expectedDocumentId) {
        byte[] secretBytes = requireValidSecret(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
        if (rawToken == null || rawToken.isBlank() || expectedDocumentId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
        }
        int dotIdx = rawToken.indexOf('.');
        if (dotIdx <= 0 || dotIdx != rawToken.lastIndexOf('.') || dotIdx == rawToken.length() - 1) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
        }

        String payloadPart = rawToken.substring(0, dotIdx);
        String sigPart = rawToken.substring(dotIdx + 1);

        try {
            byte[] providedSig = URL_DECODER.decode(sigPart);
            byte[] expectedSig = hmacSha256(payloadPart.getBytes(StandardCharsets.US_ASCII), secretBytes);
            if (!MessageDigest.isEqual(expectedSig, providedSig)) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
            }

            byte[] jsonBytes = URL_DECODER.decode(payloadPart);
            WirePayload wire = objectMapper.readValue(jsonBytes, WirePayload.class);
            if (wire.documentId() == null || !expectedDocumentId.equals(wire.documentId())) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
            }
            if (wire.userId() == null || wire.userId().isBlank()) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
            }
            Instant expiresAt = Instant.ofEpochMilli(wire.expiresAtEpochMillis());
            if (!expiresAt.isAfter(Instant.now())) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
            }
            return new WopiTokenClaims(
                    wire.documentId(),
                    wire.tenantId(),
                    wire.userId(),
                    wire.username(),
                    wire.displayName(),
                    wire.canWrite(),
                    wire.sessionLockToken(),
                    expiresAt
            );
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton WOPI invalide ou expiré.");
        }
    }

    private byte[] requireValidSecret(HttpStatus failureStatus, String message) {
        String secret = properties.getEditor().getWopiTokenSecret();
        if (secret == null || secret.isBlank()) {
            throw new ResponseStatusException(failureStatus, message);
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new ResponseStatusException(failureStatus, message);
        }
        return bytes;
    }

    private static byte[] hmacSha256(byte[] input, byte[] secretBytes) throws GeneralSecurityException {
        Mac mac = Mac.getInstance(HMAC_ALG);
        mac.init(new SecretKeySpec(secretBytes, HMAC_ALG));
        return mac.doFinal(input);
    }
}
