package com.sodepa.erp.share;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Validateur central de sécurité pour les fichiers téléversés (SEC-04).
 * <ul>
 *   <li>Contrôle la taille maximale avant lecture en mémoire : celle de
 *       {@code MULTIPART_MAX_FILE_SIZE}, 20 Mo par défaut (voir {@link #plafondOctets()}).</li>
 *   <li>Vérifie les signatures binaires (<em>magic bytes</em>) en cohérence avec l'extension déclarée.</li>
 *   <li>Rejette les exécutables (PE/ELF/shebang) et contenus actifs (HTML/SVG/script/PHP) déguisés.</li>
 *   <li>Retourne un {@code Content-Type} canonique déterminé côté serveur (ne fait jamais confiance au header client).</li>
 *   <li>Calcule l'empreinte SHA-256 en streaming sans charger tout le fichier dans la heap JVM.</li>
 * </ul>
 */
public final class FileUploadSecurityValidator {

    /** Plafond appliqué tant que la configuration ne l'a pas fixé (tests sans Spring) : 20 Mo. */
    static final long PLAFOND_PAR_DEFAUT = 20L * 1024L * 1024L;

    private static volatile long plafondOctets = PLAFOND_PAR_DEFAUT;
    private static final int HEADER_SAMPLE_BYTES = 512;

    public record StreamingHashResult(String sha256Hex, long sizeBytes) {}

    private FileUploadSecurityValidator() {}

    /**
     * Taille maximale d'un fichier téléversé, en octets.
     *
     * <p>C'est la même valeur que la limite d'envoi de Spring
     * ({@code spring.servlet.multipart.max-file-size}, variable
     * {@code MULTIPART_MAX_FILE_SIZE}) : fixée en dur à 20 Mo, elle rendait
     * vain tout relèvement de la variable (#223). {@link PlafondTeleversement}
     * la pose au démarrage.</p>
     */
    public static long plafondOctets() {
        return plafondOctets;
    }

    /** Fixe le plafond ; réservé à la configuration (voir {@link PlafondTeleversement}). */
    static void definirPlafond(long octets) {
        if (octets <= 0) {
            throw new IllegalArgumentException("Le plafond de téléversement doit être positif.");
        }
        plafondOctets = octets;
    }

    private static String enMo(long octets) {
        long mo = octets / (1024 * 1024);
        return mo > 0 ? mo + " Mo" : octets + " octets";
    }

    /**
     * Valide la taille et la signature binaire d'un {@link MultipartFile} par rapport à son extension,
     * puis retourne le type MIME canonique vérifié côté serveur.
     */
    public static String validateAndDetectContentType(MultipartFile file, String extension) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Le fichier téléversé est vide ou absent.");
        }
        long plafond = plafondOctets;
        if (file.getSize() > plafond) {
            throw new IllegalArgumentException(
                    "Taille de fichier supérieure au plafond autorisé (" + enMo(plafond) + ").");
        }
        String ext = extension != null ? extension.trim().toLowerCase(Locale.ROOT) : "";
        if (ext.isBlank()) {
            throw new IllegalArgumentException("Extension de fichier manquante.");
        }

        byte[] header;
        int read;
        try (InputStream in = file.getInputStream()) {
            header = new byte[HEADER_SAMPLE_BYTES];
            read = readUpTo(in, header);
        } catch (IOException e) {
            throw new IllegalArgumentException("Impossible de lire l'en-tête du fichier téléversé.", e);
        }
        if (read <= 0) {
            throw new IllegalArgumentException("Le fichier téléversé ne contient aucune donnée.");
        }

        rejectDangerousSignatures(header, read);

        return switch (ext) {
            case "pdf" -> {
                requireMagic(header, read, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D}, "PDF");
                yield "application/pdf";
            }
            case "png" -> {
                requireMagic(header, read,
                        new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, "PNG");
                yield "image/png";
            }
            case "jpg", "jpeg" -> {
                requireMagic(header, read, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "JPEG");
                yield "image/jpeg";
            }
            case "gif" -> {
                boolean isGif87 = startsWith(header, read, "GIF87a".getBytes(StandardCharsets.US_ASCII));
                boolean isGif89 = startsWith(header, read, "GIF89a".getBytes(StandardCharsets.US_ASCII));
                if (!isGif87 && !isGif89) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier GIF.");
                }
                yield "image/gif";
            }
            case "webp" -> {
                if (read < 12
                        || !startsWith(header, read, "RIFF".getBytes(StandardCharsets.US_ASCII))
                        || !matchesAt(header, read, 8, "WEBP".getBytes(StandardCharsets.US_ASCII))) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier WEBP.");
                }
                yield "image/webp";
            }
            case "docx" -> {
                requireZipMagic(header, read, "DOCX");
                yield "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            }
            case "xlsx" -> {
                requireZipMagic(header, read, "XLSX");
                yield "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            }
            case "pptx" -> {
                requireZipMagic(header, read, "PPTX");
                yield "application/vnd.openxmlformats-officedocument.presentationml.presentation";
            }
            case "odt" -> {
                requireZipMagic(header, read, "ODT");
                yield "application/vnd.oasis.opendocument.text";
            }
            case "ods" -> {
                requireZipMagic(header, read, "ODS");
                yield "application/vnd.oasis.opendocument.spreadsheet";
            }
            case "odp" -> {
                requireZipMagic(header, read, "ODP");
                yield "application/vnd.oasis.opendocument.presentation";
            }
            case "rtf" -> {
                requireMagic(header, read, "{\\rtf".getBytes(StandardCharsets.US_ASCII), "RTF");
                yield "application/rtf";
            }
            case "tif", "tiff" -> {
                boolean littleEndian = startsWith(header, read, new byte[]{0x49, 0x49, 0x2A, 0x00});
                boolean bigEndian = startsWith(header, read, new byte[]{0x4D, 0x4D, 0x00, 0x2A});
                if (!littleEndian && !bigEndian) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier TIFF.");
                }
                yield "image/tiff";
            }
            case "zip" -> {
                requireZipMagic(header, read, "ZIP");
                yield "application/zip";
            }
            case "doc" -> {
                requireOle2Magic(header, read, "DOC");
                yield "application/msword";
            }
            case "xls" -> {
                requireOle2Magic(header, read, "XLS");
                yield "application/vnd.ms-excel";
            }
            case "ppt" -> {
                requireOle2Magic(header, read, "PPT");
                yield "application/vnd.ms-powerpoint";
            }
            case "rar" -> {
                requireMagic(header, read, new byte[]{0x52, 0x61, 0x72, 0x21, 0x1A, 0x07}, "RAR");
                yield "application/vnd.rar";
            }
            case "mp4" -> {
                if (read < 8 || !matchesAt(header, read, 4, "ftyp".getBytes(StandardCharsets.US_ASCII))) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier MP4.");
                }
                yield "video/mp4";
            }
            case "avi" -> {
                if (read < 12
                        || !startsWith(header, read, "RIFF".getBytes(StandardCharsets.US_ASCII))
                        || !matchesAt(header, read, 8, "AVI ".getBytes(StandardCharsets.US_ASCII))) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier AVI.");
                }
                yield "video/x-msvideo";
            }
            case "mp3" -> {
                boolean id3 = startsWith(header, read, "ID3".getBytes(StandardCharsets.US_ASCII));
                boolean frameSync = read >= 2 && (header[0] & 0xFF) == 0xFF && ((header[1] & 0xE0) == 0xE0);
                if (!id3 && !frameSync) {
                    throw new IllegalArgumentException("Signature binaire invalide pour un fichier MP3.");
                }
                yield "audio/mpeg";
            }
            case "txt", "csv" -> {
                requirePlainText(header, read);
                yield "csv".equals(ext) ? "text/csv; charset=UTF-8" : "text/plain; charset=UTF-8";
            }
            default -> throw new IllegalArgumentException("Extension de fichier non autorisée : " + ext);
        };
    }

    /**
     * Calcule l'empreinte SHA-256 et la taille réelle en streaming tout en appliquant le plafond de taille.
     */
    public static StreamingHashResult computeSha256Streaming(InputStream inputStream, long maxBytes) throws IOException {
        if (inputStream == null) {
            return new StreamingHashResult(sha256Empty(), 0L);
        }
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            long total = 0L;
            int n;
            while ((n = inputStream.read(buffer)) != -1) {
                total += n;
                if (maxBytes > 0 && total > maxBytes) {
                    throw new IllegalArgumentException(
                            "Taille du flux supérieure au plafond autorisé (" + (maxBytes / (1024 * 1024)) + " Mo).");
                }
                md.update(buffer, 0, n);
            }
            return new StreamingHashResult(HexFormat.of().formatHex(md.digest()), total);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Algorithme SHA-256 indisponible", e);
        }
    }

    private static String sha256Empty() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(new byte[0]));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void rejectDangerousSignatures(byte[] header, int len) {
        // Exécutables binaires : PE/EXE (MZ), ELF, Mach-O/Java class, script shebang (#!)
        if (startsWith(header, len, new byte[]{0x4D, 0x5A})
                || startsWith(header, len, new byte[]{0x7F, 0x45, 0x4C, 0x46})
                || startsWith(header, len, new byte[]{(byte) 0xCA, (byte) 0xFE, (byte) 0xBA, (byte) 0xBE})
                || startsWith(header, len, new byte[]{0x23, 0x21})) {
            throw new IllegalArgumentException("Contenu binaire exécutable ou script interdit.");
        }
        String textPrefix = new String(header, 0, Math.min(len, HEADER_SAMPLE_BYTES), StandardCharsets.UTF_8)
                .trim()
                .toLowerCase(Locale.ROOT);
        if (textPrefix.startsWith("<!doctype html")
                || textPrefix.startsWith("<html")
                || textPrefix.startsWith("<script")
                || textPrefix.startsWith("<svg")
                || textPrefix.startsWith("<?php")
                || textPrefix.contains("<script")) {
            throw new IllegalArgumentException("Contenu actif HTML/SVG/Script/PHP interdit dans un téléversement.");
        }
    }

    private static void requireMagic(byte[] header, int len, byte[] expected, String label) {
        if (!startsWith(header, len, expected)) {
            throw new IllegalArgumentException(
                    "Le contenu binaire du fichier ne correspond pas à l'extension déclarée (" + label + ").");
        }
    }

    private static void requireZipMagic(byte[] header, int len, String label) {
        boolean localHeader = startsWith(header, len, new byte[]{0x50, 0x4B, 0x03, 0x04});
        boolean emptyArchive = startsWith(header, len, new byte[]{0x50, 0x4B, 0x05, 0x06});
        if (!localHeader && !emptyArchive) {
            throw new IllegalArgumentException(
                    "Le contenu binaire du fichier ne correspond pas à une archive " + label + " valide.");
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
                throw new IllegalArgumentException("Octet nul détecté : le fichier n'est pas un fichier texte valide.");
            }
        }
    }

    private static int readUpTo(InputStream in, byte[] buf) throws IOException {
        int total = 0;
        while (total < buf.length) {
            int n = in.read(buf, total, buf.length - total);
            if (n == -1) {
                break;
            }
            total += n;
        }
        return total;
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
