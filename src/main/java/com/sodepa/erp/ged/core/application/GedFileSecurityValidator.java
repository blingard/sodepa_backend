package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.GedValidationException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

/**
 * Validateur autonome de sécurité des fichiers du noyau GED (zéro dépendance projet hôte).
 * <p>
 * Vérifie l'extension autorisée, l'intégrité binaire (<em>magic bytes</em>), rejette tout
 * exécutable ou contenu actif (HTML/SVG/Script/PHP), assainit le nom de fichier contre la
 * traversée de répertoire, applique le plafond de taille et calcule l'empreinte SHA-256.
 * </p>
 */
public final class GedFileSecurityValidator {

    private static final int HEADER_SAMPLE_BYTES = 512;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "docx", "xlsx", "pptx", "doc", "xls", "ppt",
            "odt", "ods", "odp", "rtf",
            "png", "jpg", "jpeg", "gif", "webp", "tif", "tiff",
            "txt", "csv",
            // Courriel d'origine (RFC 5322), gardé en annexe d'un mail classé.
            "eml"
    );

    private GedFileSecurityValidator() {
    }

    public record ValidatedFilePayload(
            String sanitizedFilename,
            String extension,
            String canonicalMimeType,
            String sha256Hex,
            byte[] contentBytes
    ) {
    }

    /**
     * Valide intégralement un flux binaire entrant sous le plafond configuré (en Mo).
     */
    public static ValidatedFilePayload validateAndBuffer(
            String rawFilename,
            InputStream inputStream,
            int maxFileSizeMb
    ) {
        if (inputStream == null) {
            throw new GedValidationException("Le flux binaire du fichier est obligatoire.");
        }
        String sanitized = sanitizeFilename(rawFilename);
        String ext = extractExtension(sanitized);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new GedValidationException("Extension de fichier non autorisée en GED : " + ext);
        }

        long maxBytes = Math.max(1L, Math.min(maxFileSizeMb, 50L)) * 1024L * 1024L;
        byte[] bytes;
        String sha256;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[8192];
            long total = 0L;
            int read;
            while ((read = inputStream.read(buf)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new GedValidationException(
                            "La taille du fichier dépasse le plafond configuré (" + maxFileSizeMb + " Mo).");
                }
                md.update(buf, 0, read);
                out.write(buf, 0, read);
            }
            if (total == 0L) {
                throw new GedValidationException("Le fichier téléversé est vide.");
            }
            bytes = out.toByteArray();
            sha256 = HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", ex);
        } catch (IOException ex) {
            throw new GedValidationException("Impossible de lire le contenu du fichier téléversé.", ex);
        }

        String canonicalMime = detectAndVerifyMime(bytes, ext);
        return new ValidatedFilePayload(sanitized, ext, canonicalMime, sha256, bytes);
    }

    public static String sanitizeFilename(String rawFilename) {
        if (rawFilename == null || rawFilename.isBlank()) {
            throw new GedValidationException("Le nom du fichier est obligatoire.");
        }
        if (rawFilename.contains("..") || rawFilename.chars().anyMatch(c -> c < 32 || c == 127)) {
            throw new GedValidationException("Nom de fichier rejeté (caractères de contrôle ou traversée de chemin).");
        }
        String leaf = Paths.get(rawFilename.replace("\\", "/")).getFileName().toString().trim();
        String cleaned = leaf.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (cleaned.isBlank() || cleaned.startsWith(".") || !cleaned.contains(".")) {
            throw new GedValidationException("Nom ou extension de fichier invalide : " + leaf);
        }
        return cleaned.length() <= 200 ? cleaned : cleaned.substring(0, 200);
    }

    public static String sanitizeObjectKey(String rawKey) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new GedValidationException("Clé objet S3 manquante.");
        }
        String trimmed = rawKey.trim();
        if (trimmed.length() > 512
                || trimmed.startsWith("/")
                || trimmed.contains("..")
                || trimmed.contains("\\")
                || trimmed.contains("//")
                || trimmed.chars().anyMatch(c -> c < 32 || c == 127)) {
            throw new GedValidationException("Clé objet S3 invalide (caractères interdits ou traversée détectée).");
        }
        return trimmed;
    }

    private static String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            throw new GedValidationException("Extension de fichier manquante.");
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private static String detectAndVerifyMime(byte[] bytes, String ext) {
        int len = Math.min(bytes.length, HEADER_SAMPLE_BYTES);
        rejectDangerousSignatures(bytes, len, ext);

        return switch (ext) {
            case "pdf" -> {
                requireMagic(bytes, len, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D}, "PDF");
                yield "application/pdf";
            }
            case "png" -> {
                requireMagic(bytes, len,
                        new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, "PNG");
                yield "image/png";
            }
            case "jpg", "jpeg" -> {
                requireMagic(bytes, len, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "JPEG");
                yield "image/jpeg";
            }
            case "gif" -> {
                boolean g87 = startsWith(bytes, len, "GIF87a".getBytes(StandardCharsets.US_ASCII));
                boolean g89 = startsWith(bytes, len, "GIF89a".getBytes(StandardCharsets.US_ASCII));
                if (!g87 && !g89) {
                    throw new GedValidationException("Signature binaire GIF invalide.");
                }
                yield "image/gif";
            }
            case "webp" -> {
                if (len < 12
                        || !startsWith(bytes, len, "RIFF".getBytes(StandardCharsets.US_ASCII))
                        || !matchesAt(bytes, len, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) {
                    throw new GedValidationException("Signature binaire WEBP invalide.");
                }
                yield "image/webp";
            }
            case "tif", "tiff" -> {
                boolean le = startsWith(bytes, len, new byte[]{0x49, 0x49, 0x2A, 0x00});
                boolean be = startsWith(bytes, len, new byte[]{0x4D, 0x4D, 0x00, 0x2A});
                if (!le && !be) {
                    throw new GedValidationException("Signature binaire TIFF invalide.");
                }
                yield "image/tiff";
            }
            case "docx" -> {
                requireZipMagic(bytes, len, "DOCX");
                yield "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            }
            case "xlsx" -> {
                requireZipMagic(bytes, len, "XLSX");
                yield "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            }
            case "pptx" -> {
                requireZipMagic(bytes, len, "PPTX");
                yield "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            }
            case "odt" -> {
                requireZipMagic(bytes, len, "ODT");
                yield "application/vnd.oasis.opendocument.text";
            }
            case "ods" -> {
                requireZipMagic(bytes, len, "ODS");
                yield "application/vnd.oasis.opendocument.spreadsheet";
            }
            case "odp" -> {
                requireZipMagic(bytes, len, "ODP");
                yield "application/vnd.oasis.opendocument.presentation";
            }
            case "rtf" -> {
                requireMagic(bytes, len, "{\\rtf".getBytes(StandardCharsets.US_ASCII), "RTF");
                yield "application/rtf";
            }
            case "doc" -> {
                requireOle2Magic(bytes, len, "DOC");
                yield "application/msword";
            }
            case "xls" -> {
                requireOle2Magic(bytes, len, "XLS");
                yield "application/vnd.ms-excel";
            }
            case "ppt" -> {
                requireOle2Magic(bytes, len, "PPT");
                yield "application/vnd.ms-powerpoint";
            }
            case "txt", "csv" -> {
                requirePlainText(bytes, len);
                yield "csv".equals(ext) ? "text/csv; charset=UTF-8" : "text/plain; charset=UTF-8";
            }
            case "eml" -> {
                requirePlainText(bytes, len);
                requireMailHeaders(bytes, len);
                yield "message/rfc822";
            }
            default -> throw new GedValidationException("Extension non supportée : " + ext);
        };
    }

    private static void rejectDangerousSignatures(byte[] header, int len, String ext) {
        if (startsWith(header, len, new byte[]{0x4D, 0x5A})
                || startsWith(header, len, new byte[]{0x7F, 0x45, 0x4C, 0x46})
                || startsWith(header, len, new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE})
                || startsWith(header, len, new byte[]{0x23, 0x21})) {
            throw new GedValidationException("Contenu binaire exécutable ou script interdit.");
        }
        String textPrefix = new String(header, 0, len, StandardCharsets.UTF_8)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (textPrefix.startsWith("<!doctype html")
                || textPrefix.startsWith("<html")
                || textPrefix.startsWith("<script")
                || textPrefix.startsWith("<svg")
                || textPrefix.startsWith("<?php")
                // Un courriel peut citer du HTML dans ses premières lignes : il est gardé tel
                // quel, servi en message/rfc822, jamais affiché comme une page.
                || (!"eml".equals(ext) && textPrefix.contains("<script"))) {
            throw new GedValidationException("Contenu actif HTML/SVG/Script/PHP interdit dans un document GED.");
        }
    }

    private static void requireMagic(byte[] header, int len, byte[] expected, String label) {
        if (!startsWith(header, len, expected)) {
            throw new GedValidationException("Le contenu binaire ne correspond pas à une signature " + label + " valide.");
        }
    }

    private static void requireZipMagic(byte[] header, int len, String label) {
        boolean localHeader = startsWith(header, len, new byte[]{0x50, 0x4B, 0x03, 0x04});
        boolean emptyArchive = startsWith(header, len, new byte[]{0x50, 0x4B, 0x05, 0x06});
        if (!localHeader && !emptyArchive) {
            throw new GedValidationException("Archive bureautique " + label + " invalide.");
        }
    }

    private static void requireOle2Magic(byte[] header, int len, String label) {
        requireMagic(header, len,
                new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0, (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1},
                label);
    }

    private static void requirePlainText(byte[] header, int len) {
        for (int i = 0; i < len; i++) {
            if (header[i] == 0x00) {
                throw new GedValidationException("Octet nul détecté dans un fichier texte.");
            }
        }
    }

    /** Un courriel commence par un champ d'en-tête : {@code Nom: valeur} (RFC 5322). */
    private static void requireMailHeaders(byte[] header, int len) {
        String debut = new String(header, 0, len, StandardCharsets.US_ASCII);
        if (!debut.matches("(?s)[A-Za-z0-9-]{1,76}:.*")) {
            throw new GedValidationException("Le contenu ne correspond pas à un courriel (RFC 5322) valide.");
        }
    }

    private static boolean startsWith(byte[] data, int len, byte[] prefix) {
        return matchesAt(data, len, 0, prefix);
    }

    private static boolean matchesAt(byte[] data, int len, int offset, byte[] expected) {
        if (offset < 0 || len < offset + expected.length) {
            return false;
        }
        for (int i = 0; i < expected.length; i++) {
            if (data[offset + i] != expected[i]) {
                return false;
            }
        }
        return true;
    }
}
