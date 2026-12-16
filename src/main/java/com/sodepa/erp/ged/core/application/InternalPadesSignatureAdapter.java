package com.sodepa.erp.ged.core.application;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedSignaturePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureInterface;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.cert.X509CertificateHolder;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.SignerInformationVerifier;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.bouncycastle.util.Store;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.Enumeration;
import java.util.HexFormat;
import java.util.List;
import java.util.TimeZone;

/**
 * Adaptateur interne de signature cryptographique PAdES (CMS/PKCS#7 détachée {@code ETSI.CAdES.detached})
 * avec tampon visuel et QR Code vectoriel de vérification d'authenticité.
 * <p>
 * Strictement fail-closed : refuse de signer sans keystore X.509 explicitement configuré.
 * </p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InternalPadesSignatureAdapter implements GedSignaturePort {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int VERIFICATION_CODE_LEN = 20;
    private static final int SIGNATURE_RESERVE_BYTES = 16384;
    private static final DateTimeFormatter UTC_STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss'Z'")
            .withZone(ZoneOffset.UTC);
    private static final Provider BC_PROVIDER = new BouncyCastleProvider();
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final GedProperties properties;

    @Override
    public GedSignedPdfResult signPdf(GedSignatureCommand command) {
        if (command == null || command.pdfBytes() == null || command.pdfBytes().length == 0) {
            throw new GedValidationException("Aucun flux PDF fourni pour la signature PAdES.");
        }
        SigningMaterial material = loadSigningMaterial();
        Instant signedAt = Instant.now();
        String verificationCode = generateVerificationCode();
        String qrPayload = buildVerificationPayload(command.verificationUrl(), verificationCode);
        String sourceSha16 = sha256Hex(command.pdfBytes()).substring(0, 16);

        try {
            byte[] stampedPdf = stampVisualBlockAndQrCode(
                    command.pdfBytes(),
                    command.signerDisplayName(),
                    command.signerFunction(),
                    command.numeroChrono(),
                    verificationCode,
                    qrPayload,
                    sourceSha16,
                    signedAt
            );

            byte[] signedPdf = applyDetachedPadesSignature(stampedPdf, command, material, signedAt);
            String finalSha256 = sha256Hex(signedPdf);
            String subjectDn = material.leafCertificate().getSubjectX500Principal().getName();

            return new GedSignedPdfResult(
                    signedPdf,
                    finalSha256,
                    subjectDn,
                    verificationCode,
                    signedAt
            );
        } catch (ResponseStatusException | GedValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[GED-PADES] Échec signature PAdES document {}: {}", command.documentId(), ex.getMessage(), ex);
            throw new IllegalStateException("Échec de l'apposition de la signature PAdES.", ex);
        }
    }

    @Override
    public GedSignatureVerification verifySignedPdf(InputStream pdfContent) {
        if (pdfContent == null) {
            return new GedSignatureVerification(false, false, null, null, "Flux PDF manquant.");
        }
        try {
            byte[] pdfBytes = pdfContent.readAllBytes();
            if (pdfBytes.length < 8) {
                return new GedSignatureVerification(false, false, null, null, "Fichier PDF vide ou tronqué.");
            }
            try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
                List<PDSignature> signatures = doc.getSignatureDictionaries();
                if (signatures == null || signatures.isEmpty()) {
                    return new GedSignatureVerification(false, false, null, null, "Aucune signature PAdES présente.");
                }
                PDSignature sig = signatures.get(signatures.size() - 1);
                int[] br = sig.getByteRange();
                if (br == null || br.length != 4 || br[0] != 0 || br[1] <= 0 || br[2] <= br[1] || br[3] <= 0) {
                    return new GedSignatureVerification(false, false, null, null, "ByteRange PAdES invalide.");
                }
                long signedEnd = (long) br[2] + (long) br[3];
                if (signedEnd != pdfBytes.length) {
                    return new GedSignatureVerification(false, false, null, null,
                            "Document modifié ou complété après signature (ByteRange incomplet).");
                }

                byte[] signedBytes = sig.getSignedContent(pdfBytes);
                byte[] cmsSignature = sig.getContents(pdfBytes);
                if (cmsSignature == null || cmsSignature.length == 0) {
                    return new GedSignatureVerification(false, false, null, null, "Enveloppe CMS PAdES vide.");
                }

                CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(signedBytes), cmsSignature);
                Store<X509CertificateHolder> certStore = cms.getCertificates();
                Collection<SignerInformation> signers = cms.getSignerInfos().getSigners();
                if (signers.isEmpty()) {
                    return new GedSignatureVerification(false, false, null, null, "Aucun SignerInfo CMS.");
                }

                String subject = null;
                boolean allValid = true;
                for (SignerInformation signer : signers) {
                    @SuppressWarnings("unchecked")
                    Collection<X509CertificateHolder> matches = certStore.getMatches(signer.getSID());
                    if (matches.isEmpty()) {
                        allValid = false;
                        break;
                    }
                    X509CertificateHolder certHolder = matches.iterator().next();
                    subject = certHolder.getSubject().toString();
                    SignerInformationVerifier verifier = new JcaSimpleSignerInfoVerifierBuilder()
                            .setProvider(BC_PROVIDER)
                            .build(certHolder);
                    if (!signer.verify(verifier)) {
                        allValid = false;
                        break;
                    }
                }

                Instant signedAt = sig.getSignDate() != null ? sig.getSignDate().toInstant() : null;
                String msg = allValid
                        ? "Signature PAdES cryptographiquement valide et document intègre."
                        : "Signature PAdES invalide ou empreinte altérée.";
                return new GedSignatureVerification(allValid, allValid, subject, signedAt, msg);
            }
        } catch (Exception ex) {
            return new GedSignatureVerification(false, false, null, null,
                    "Impossible de vérifier la signature PAdES : " + ex.getMessage());
        }
    }

    private byte[] stampVisualBlockAndQrCode(
            byte[] pdfBytes,
            String signerName,
            String signerFunction,
            String chrono,
            String verificationCode,
            String qrPayload,
            String sourceSha16,
            Instant signedAt
    ) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdfBytes);
             ByteArrayOutputStream stampedOut = new ByteArrayOutputStream()) {
            int pageCount = doc.getNumberOfPages();
            if (pageCount <= 0) {
                throw new GedValidationException("Le PDF à signer ne contient aucune page.");
            }
            PDPage lastPage = doc.getPage(pageCount - 1);
            PDRectangle box = lastPage.getCropBox() != null ? lastPage.getCropBox() : lastPage.getMediaBox();

            float stampWidth = Math.min(270f, Math.max(180f, box.getWidth() - 40f));
            float stampHeight = 68f;
            float stampX = Math.max(box.getLowerLeftX() + 18f, box.getUpperRightX() - stampWidth - 18f);
            float stampY = box.getLowerLeftY() + 18f;

            QRCodeWriter qrWriter = new QRCodeWriter();
            BitMatrix qr = qrWriter.encode(qrPayload, BarcodeFormat.QR_CODE, 0, 0);

            PDType1Font fontBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);

            try (PDPageContentStream cs = new PDPageContentStream(
                    doc, lastPage, PDPageContentStream.AppendMode.APPEND, true, true)) {
                // Fond clair & bordure du cartouche PAdES
                cs.setNonStrokingColor(new Color(248, 250, 252));
                cs.addRect(stampX, stampY, stampWidth, stampHeight);
                cs.fill();

                cs.setStrokingColor(new Color(30, 64, 175));
                cs.setLineWidth(0.75f);
                cs.addRect(stampX, stampY, stampWidth, stampHeight);
                cs.stroke();

                // Rendu vectoriel du QR Code à gauche du cartouche
                float qrSize = 54f;
                float qrOriginX = stampX + 7f;
                float qrOriginY = stampY + 7f;
                int matrixSize = Math.max(qr.getWidth(), qr.getHeight());
                float cell = qrSize / matrixSize;

                cs.setNonStrokingColor(Color.WHITE);
                cs.addRect(qrOriginX, qrOriginY, qrSize, qrSize);
                cs.fill();

                cs.setNonStrokingColor(Color.BLACK);
                for (int y = 0; y < qr.getHeight(); y++) {
                    for (int x = 0; x < qr.getWidth(); x++) {
                        if (qr.get(x, y)) {
                            float rx = qrOriginX + (x * cell);
                            float ry = qrOriginY + ((qr.getHeight() - 1 - y) * cell);
                            cs.addRect(rx, ry, cell, cell);
                        }
                    }
                }
                cs.fill();

                // Mentions de signature et code QR à droite
                float textX = qrOriginX + qrSize + 8f;
                float textY = stampY + stampHeight - 13f;

                cs.setNonStrokingColor(new Color(15, 23, 42));
                writeLine(cs, fontBold, 7.2f, textX, textY, "SIGNE ELECTRONIQUEMENT (PAdES)");
                writeLine(cs, fontRegular, 6.4f, textX, textY - 10f,
                        "Par : " + sanitizeWinAnsi(signerName, 36));
                if (signerFunction != null && !signerFunction.isBlank()) {
                    writeLine(cs, fontRegular, 6.0f, textX, textY - 19f,
                            "Qualite : " + sanitizeWinAnsi(signerFunction, 36));
                } else {
                    writeLine(cs, fontRegular, 6.0f, textX, textY - 19f,
                            "Chrono : " + sanitizeWinAnsi(chrono, 34));
                }
                writeLine(cs, fontRegular, 6.0f, textX, textY - 28f,
                        "Date UTC : " + UTC_STAMP.format(signedAt));
                writeLine(cs, fontBold, 6.0f, textX, textY - 37f,
                        "Code : " + verificationCode);
                writeLine(cs, fontRegular, 5.6f, textX, textY - 46f,
                        "Ref SHA-256 : " + sourceSha16 + "...");
            }

            doc.save(stampedOut);
            return stampedOut.toByteArray();
        }
    }

    private byte[] applyDetachedPadesSignature(
            byte[] stampedPdf,
            GedSignatureCommand command,
            SigningMaterial material,
            Instant signedAt
    ) throws IOException {
        try (PDDocument doc = Loader.loadPDF(stampedPdf);
             SignatureOptions options = new SignatureOptions();
             ByteArrayOutputStream signedOut = new ByteArrayOutputStream()) {

            PDSignature signature = new PDSignature();
            signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
            signature.setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED);
            signature.setName(sanitizeWinAnsi(command.signerDisplayName(), 120));
            signature.setReason(sanitizeWinAnsi(
                    command.signerFunction() != null && !command.signerFunction().isBlank()
                            ? "Signature electronique SODEPA - " + command.signerFunction()
                            : "Validation et scellement electronique GED SODEPA", 150));
            signature.setLocation("SODEPA GED");

            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.setTimeInMillis(signedAt.toEpochMilli());
            signature.setSignDate(cal);

            options.setPreferredSignatureSize(SIGNATURE_RESERVE_BYTES);
            SignatureInterface signatureInterface = content -> buildCmsDetachedSignature(content, material);
            doc.addSignature(signature, signatureInterface, options);
            doc.saveIncremental(signedOut);
            return signedOut.toByteArray();
        }
    }

    private byte[] buildCmsDetachedSignature(InputStream content, SigningMaterial material) throws IOException {
        try {
            byte[] contentToSign = content.readAllBytes();
            String keyAlgorithm = material.privateKey().getAlgorithm();
            String sigAlg = "EC".equalsIgnoreCase(keyAlgorithm) ? "SHA256withECDSA" : "SHA256withRSA";

            X509Certificate cert = material.leafCertificate();
            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            ContentSigner shaSigner = new JcaContentSignerBuilder(sigAlg)
                    .setProvider(BC_PROVIDER)
                    .build(material.privateKey());

            generator.addSignerInfoGenerator(
                    new JcaSignerInfoGeneratorBuilder(
                            new JcaDigestCalculatorProviderBuilder().setProvider(BC_PROVIDER).build()
                    ).build(shaSigner, new JcaX509CertificateHolder(cert))
            );
            generator.addCertificates(new JcaCertStore(Arrays.asList(material.certificateChain())));

            CMSSignedData cmsSignedData = generator.generate(new CMSProcessableByteArray(contentToSign), false);
            return cmsSignedData.getEncoded();
        } catch (Exception ex) {
            throw new IOException("Impossible de générer l'enveloppe CMS PAdES.", ex);
        }
    }

    private SigningMaterial loadSigningMaterial() {
        GedProperties.Signature cfg = properties.getSignature();
        if (cfg.getKeystorePath() == null || cfg.getKeystorePath().isBlank()
                || cfg.getKeystorePassword() == null || cfg.getKeystorePassword().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Signature PAdES indisponible : keystore X.509 non configuré (ged.signature.keystore-path)."
            );
        }

        String storeType = (cfg.getKeystoreType() != null && !cfg.getKeystoreType().isBlank())
                ? cfg.getKeystoreType().trim()
                : "PKCS12";
        char[] storePass = cfg.getKeystorePassword().toCharArray();
        char[] keyPass = (cfg.getKeyPassword() != null && !cfg.getKeyPassword().isEmpty())
                ? cfg.getKeyPassword().toCharArray()
                : storePass;

        try (InputStream ksStream = openKeystoreStream(cfg.getKeystorePath().trim())) {
            KeyStore ks = KeyStore.getInstance(storeType);
            ks.load(ksStream, storePass);

            String alias = resolveAlias(ks, cfg.getKeyAlias());
            PrivateKey privateKey = (PrivateKey) ks.getKey(alias, keyPass);
            if (privateKey == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Clé privée introuvable dans le keystore PAdES pour l'alias : " + alias);
            }
            Certificate[] rawChain = ks.getCertificateChain(alias);
            if (rawChain == null || rawChain.length == 0) {
                Certificate single = ks.getCertificate(alias);
                if (single == null) {
                    throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                            "Chaîne X.509 introuvable pour l'alias : " + alias);
                }
                rawChain = new Certificate[]{single};
            }
            X509Certificate[] x509Chain = Arrays.stream(rawChain)
                    .filter(X509Certificate.class::isInstance)
                    .map(X509Certificate.class::cast)
                    .toArray(X509Certificate[]::new);
            if (x509Chain.length == 0) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "Aucun certificat X.509 valide dans le keystore PAdES.");
            }
            return new SigningMaterial(privateKey, x509Chain);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("[GED-PADES] Erreur chargement keystore {}: {}", cfg.getKeystorePath(), ex.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Certificat X.509 de signature PAdES illisible ou mot de passe invalide.");
        }
    }

    private static InputStream openKeystoreStream(String rawPath) throws IOException {
        if (rawPath.startsWith("classpath:")) {
            String cp = rawPath.substring("classpath:".length()).replaceFirst("^/+", "");
            InputStream stream = Thread.currentThread().getContextClassLoader().getResourceAsStream(cp);
            if (stream == null) {
                throw new IOException("Ressource classpath introuvable : " + cp);
            }
            return stream;
        }
        String fsPath = rawPath.startsWith("file:") ? Path.of(java.net.URI.create(rawPath)).toString() : rawPath;
        return Files.newInputStream(Path.of(fsPath));
    }

    private static String resolveAlias(KeyStore ks, String configuredAlias) throws Exception {
        if (configuredAlias != null && !configuredAlias.isBlank()) {
            String trimmed = configuredAlias.trim();
            if (ks.isKeyEntry(trimmed)) {
                return trimmed;
            }
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Alias de clé PAdES introuvable : " + trimmed);
        }
        Enumeration<String> aliases = ks.aliases();
        while (aliases.hasMoreElements()) {
            String candidate = aliases.nextElement();
            if (ks.isKeyEntry(candidate)) {
                return candidate;
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Aucune entrée de clé privée dans le keystore PAdES.");
    }

    private static void writeLine(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static String generateVerificationCode() {
        StringBuilder sb = new StringBuilder(4 + VERIFICATION_CODE_LEN);
        sb.append("GED-");
        for (int i = 0; i < VERIFICATION_CODE_LEN; i++) {
            sb.append(CODE_ALPHABET.charAt(SECURE_RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    private String buildVerificationPayload(String requestedBaseUrl, String code) {
        String base = (requestedBaseUrl != null && !requestedBaseUrl.isBlank())
                ? requestedBaseUrl.trim()
                : properties.getSignature().getVerifyBaseUrl();
        if (base == null || base.isBlank()) {
            return "GED:VERIFY:" + code;
        }
        String trimmed = base.trim().replaceAll("/+$", "");
        if (trimmed.contains("{code}")) {
            return trimmed.replace("{code}", code);
        }
        return trimmed + "/public/ged/verify/" + code;
    }

    static String sanitizeWinAnsi(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) {
            return "-";
        }
        String replaced = raw
                .replace('\u2014', '-')
                .replace('\u2013', '-')
                .replace('\u2019', '\'')
                .replace('\u2018', '\'')
                .replace('\u00A0', ' ')
                .replaceAll("[\\r\\n\\t]+", " ")
                .trim();
        StringBuilder clean = new StringBuilder(replaced.length());
        for (int i = 0; i < replaced.length(); i++) {
            char ch = replaced.charAt(i);
            if ((ch >= 0x20 && ch <= 0x7E) || (ch >= 0xA0 && ch <= 0xFF)) {
                clean.append(ch);
            } else {
                clean.append('?');
            }
        }
        String res = clean.toString().trim();
        if (res.length() > maxLen) {
            return res.substring(0, maxLen);
        }
        return res.isEmpty() ? "-" : res;
    }

    private static String sha256Hex(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }

    private record SigningMaterial(
            PrivateKey privateKey,
            X509Certificate[] certificateChain
    ) {
        X509Certificate leafCertificate() {
            return certificateChain[0];
        }
    }
}
