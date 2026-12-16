package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Validateur cryptographique MS-WOPI des en-têtes {@code X-WOPI-Proof}, {@code X-WOPI-ProofOld}
 * et {@code X-WOPI-TimeStamp} (clés RSA publiques issues de Collabora {@code /hosting/discovery}).
 */
@Service
public class GedWopiProofValidator {

    /** Différence entre l'époque .NET (0001-01-01) et Unix (1970-01-01) en ticks de 100 ns. */
    static final long DOTNET_UNIX_EPOCH_OFFSET_TICKS = 621_355_968_000_000_000L;
    static final long TICKS_PER_SECOND = 10_000_000L;
    private static final long MAX_SKEW_TICKS = 1200L * TICKS_PER_SECOND;
    private static final long REFRESH_COOLDOWN_MS = 60_000L;

    public record ProofKeyPair(RSAPublicKey currentKey, RSAPublicKey oldKey) {
    }

    private final GedProperties properties;
    private final Supplier<ProofKeyPair> keySupplier;
    private final AtomicReference<ProofKeyPair> cachedKeys = new AtomicReference<>();
    private final AtomicLong lastRefreshAttemptMs = new AtomicLong(0L);

    @Autowired
    public GedWopiProofValidator(GedProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        RestClient restClient = RestClient.builder().requestFactory(factory).build();
        this.keySupplier = () -> fetchDiscoveryKeys(restClient, properties);
    }

    public GedWopiProofValidator(GedProperties properties, Supplier<ProofKeyPair> keySupplier) {
        this.properties = properties;
        this.keySupplier = keySupplier;
    }

    public void validateOrThrow(
            String accessToken,
            String fullRequestUrl,
            String wopiProofHeader,
            String wopiProofOldHeader,
            String wopiTimestampHeader
    ) {
        if (!properties.getEditor().isRequireWopiProof()) {
            return;
        }
        if (accessToken == null || accessToken.isBlank()
                || fullRequestUrl == null || fullRequestUrl.isBlank()
                || wopiProofHeader == null || wopiProofHeader.isBlank()
                || wopiTimestampHeader == null || wopiTimestampHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "En-têtes de preuve WOPI manquants.");
        }

        long ticks;
        try {
            ticks = Long.parseLong(wopiTimestampHeader.trim());
        } catch (NumberFormatException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Horodatage X-WOPI-TimeStamp invalide.");
        }

        long nowTicks = instantToDotNetTicks(Instant.now());
        if (Math.abs(nowTicks - ticks) > MAX_SKEW_TICKS) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Horodatage X-WOPI-TimeStamp expiré ou hors fenêtre.");
        }

        byte[] proofSig = decodeBase64Strict(wopiProofHeader);
        byte[] proofOldSig = (wopiProofOldHeader != null && !wopiProofOldHeader.isBlank())
                ? decodeBase64Strict(wopiProofOldHeader)
                : null;
        byte[] expectedInput = buildProofBytes(accessToken, fullRequestUrl, ticks);

        ProofKeyPair keys = cachedKeys.get();
        if (keys != null && matchesAny(expectedInput, proofSig, proofOldSig, keys)) {
            return;
        }

        keys = refreshKeysIfAllowed();
        if (keys != null && matchesAny(expectedInput, proofSig, proofOldSig, keys)) {
            return;
        }

        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Signature X-WOPI-Proof RSA invalide.");
    }

    public static long instantToDotNetTicks(Instant instant) {
        return DOTNET_UNIX_EPOCH_OFFSET_TICKS
                + (instant.getEpochSecond() * TICKS_PER_SECOND)
                + (instant.getNano() / 100L);
    }

    public static byte[] buildProofBytes(String accessToken, String fullRequestUrl, long ticks) {
        byte[] tokenBytes = accessToken.getBytes(StandardCharsets.UTF_8);
        byte[] urlBytes = fullRequestUrl.toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] tsBytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(ticks).array();

        ByteBuffer buf = ByteBuffer.allocate(4 + tokenBytes.length + 4 + urlBytes.length + 4 + tsBytes.length)
                .order(ByteOrder.BIG_ENDIAN);
        buf.putInt(tokenBytes.length);
        buf.put(tokenBytes);
        buf.putInt(urlBytes.length);
        buf.put(urlBytes);
        buf.putInt(tsBytes.length);
        buf.put(tsBytes);
        return buf.array();
    }

    private ProofKeyPair refreshKeysIfAllowed() {
        long nowMs = System.currentTimeMillis();
        long prev = lastRefreshAttemptMs.get();
        if (cachedKeys.get() != null && (nowMs - prev) < REFRESH_COOLDOWN_MS) {
            return cachedKeys.get();
        }
        if (lastRefreshAttemptMs.compareAndSet(prev, nowMs) || cachedKeys.get() == null) {
            try {
                ProofKeyPair fresh = keySupplier.get();
                if (fresh != null && (fresh.currentKey() != null || fresh.oldKey() != null)) {
                    cachedKeys.set(fresh);
                }
            } catch (RuntimeException ex) {
                // Fail-closed géré par le vérificateur appelant si aucune clé valide n'est disponible.
            }
        }
        return cachedKeys.get();
    }

    private static boolean matchesAny(byte[] input, byte[] proofSig, byte[] proofOldSig, ProofKeyPair keys) {
        if (keys.currentKey() != null && verifyRsaSha256(input, proofSig, keys.currentKey())) {
            return true;
        }
        if (proofOldSig != null && keys.currentKey() != null && verifyRsaSha256(input, proofOldSig, keys.currentKey())) {
            return true;
        }
        return keys.oldKey() != null && verifyRsaSha256(input, proofSig, keys.oldKey());
    }

    private static boolean verifyRsaSha256(byte[] data, byte[] signatureBytes, RSAPublicKey publicKey) {
        try {
            Signature sig = Signature.getInstance("SHA256withRSA");
            sig.initVerify(publicKey);
            sig.update(data);
            return sig.verify(signatureBytes);
        } catch (Exception ex) {
            return false;
        }
    }

    private static byte[] decodeBase64Strict(String raw) {
        try {
            return Base64.getDecoder().decode(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Signature X-WOPI-Proof malformée.");
        }
    }

    static ProofKeyPair parseDiscoveryXml(String xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            dbf.setFeature("http://xml.org/sax/features/external-general-entities", false);
            dbf.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            dbf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            dbf.setXIncludeAware(false);
            dbf.setExpandEntityReferences(false);

            Document doc = dbf.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList list = doc.getElementsByTagName("proof-key");
            if (list.getLength() == 0) {
                return new ProofKeyPair(null, null);
            }
            Element el = (Element) list.item(0);
            RSAPublicKey current = parseRsaKey(el.getAttribute("modulus"), el.getAttribute("exponent"));
            RSAPublicKey old = parseRsaKey(el.getAttribute("oldmodulus"), el.getAttribute("oldexponent"));
            return new ProofKeyPair(current, old);
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Discovery WOPI XML invalide.", ex);
        }
    }

    private static ProofKeyPair fetchDiscoveryKeys(RestClient restClient, GedProperties properties) {
        String discoveryBase = properties.getEditor().getCollaboraDiscoveryUrl();
        if (discoveryBase == null || discoveryBase.isBlank()) {
            discoveryBase = properties.getEditor().getCollaboraPublicUrl();
        }
        if (discoveryBase == null || discoveryBase.isBlank()) {
            throw new IllegalStateException("URL discovery Collabora non configurée.");
        }
        String cleanBase = discoveryBase.trim().replaceAll("/+$", "");
        String xml = restClient.get()
                .uri(cleanBase + "/hosting/discovery")
                .retrieve()
                .body(String.class);
        if (xml == null || xml.isBlank()) {
            throw new IllegalStateException("Réponse /hosting/discovery vide.");
        }
        return parseDiscoveryXml(xml);
    }

    private static RSAPublicKey parseRsaKey(String modulusB64, String exponentB64) throws Exception {
        if (modulusB64 == null || modulusB64.isBlank() || exponentB64 == null || exponentB64.isBlank()) {
            return null;
        }
        BigInteger modulus = new BigInteger(1, Base64.getDecoder().decode(modulusB64.trim()));
        BigInteger exponent = new BigInteger(1, Base64.getDecoder().decode(exponentB64.trim()));
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
    }
}
