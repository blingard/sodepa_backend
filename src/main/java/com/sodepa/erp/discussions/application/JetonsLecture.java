package com.sodepa.erp.discussions.application;

import com.sodepa.erp.discussions.config.VisioProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Le droit de lire une vidéo pendant quelques heures. Le lecteur du navigateur
 * demande la vidéo par morceaux, sans pouvoir présenter la session : il présente
 * ce jeton, signé par l'ERP, que nul ne peut fabriquer ni prolonger.
 */
@Component
@RequiredArgsConstructor
public class JetonsLecture {

    /** Le temps de revoir une longue réunion, avec des pauses. */
    static final Duration VALIDITE = Duration.ofHours(4);
    private static final String USAGE = "lecture-enregistrement";
    private static final int CONTENU = 24;

    private final VisioProperties proprietes;

    String pour(UUID document) {
        return pour(document, Instant.now().plus(VALIDITE));
    }

    String pour(UUID document, Instant fin) {
        byte[] contenu = ByteBuffer.allocate(CONTENU).putLong(document.getMostSignificantBits())
                .putLong(document.getLeastSignificantBits()).putLong(fin.getEpochSecond()).array();
        byte[] signature = signer(contenu);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(
                ByteBuffer.allocate(CONTENU + signature.length).put(contenu).put(signature).array());
    }

    /** Le document que ce jeton ouvre ; vide s'il est faux ou périmé. */
    public Optional<UUID> lire(String jeton) {
        byte[] octets;
        try {
            octets = Base64.getUrlDecoder().decode(jeton);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (octets.length <= CONTENU) {
            return Optional.empty();
        }
        ByteBuffer lu = ByteBuffer.wrap(octets);
        byte[] contenu = new byte[CONTENU];
        byte[] signature = new byte[octets.length - CONTENU];
        lu.get(contenu).get(signature);
        if (!MessageDigest.isEqual(signature, signer(contenu))) {
            return Optional.empty();
        }
        ByteBuffer champs = ByteBuffer.wrap(contenu);
        UUID document = new UUID(champs.getLong(), champs.getLong());
        return Instant.ofEpochSecond(champs.getLong()).isAfter(Instant.now()) ? Optional.of(document)
                : Optional.empty();
    }

    private byte[] signer(byte[] contenu) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(proprietes.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            // L'usage sépare ces signatures de celles des entrées en appel, faites avec le même secret.
            mac.update(USAGE.getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(contenu);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
