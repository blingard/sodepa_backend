package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Port interne d'abstraction du moteur OCR (Apache Tika Server ou binaire local Tesseract).
 */
public interface GedOcrEngine {

    String recognizeImage(byte[] imageBytes, String filename, String languages);

    boolean isAvailable();

    /**
     * Implémentation composite privilégiant Apache Tika Server lorsqu'une URL est configurée,
     * avec repli vers la commande locale {@code tesseract}.
     */
    @Component
    @Slf4j
    class CompositeGedOcrEngine implements GedOcrEngine {

        private static final Pattern SAFE_LANG_PATTERN = Pattern.compile("^[a-z]{2,4}(\\+[a-z]{2,4})*$");

        private final GedProperties properties;
        private final RestClient restClient;

        @Autowired
        public CompositeGedOcrEngine(GedProperties properties) {
            this.properties = properties;
            this.restClient = RestClient.create();
        }

        public CompositeGedOcrEngine(GedProperties properties, RestClient restClient) {
            this.properties = properties;
            this.restClient = restClient != null ? restClient : RestClient.create();
        }

        @Override
        public boolean isAvailable() {
            String tikaUrl = properties.getSearch().getTikaUrl();
            if (tikaUrl != null && !tikaUrl.isBlank()) {
                return true;
            }
            return isTesseractCliAvailable();
        }

        @Override
        public String recognizeImage(byte[] imageBytes, String filename, String languages) {
            if (imageBytes == null || imageBytes.length == 0) {
                return "";
            }
            String safeLangs = sanitizeLanguages(languages);
            String tikaUrl = properties.getSearch().getTikaUrl();
            if (tikaUrl != null && !tikaUrl.isBlank()) {
                return recognizeViaTikaServer(tikaUrl.trim(), imageBytes, safeLangs);
            }
            return recognizeViaTesseractCli(imageBytes, filename, safeLangs);
        }

        private String recognizeViaTikaServer(String baseUrl, byte[] imageBytes, String languages) {
            String endpoint = baseUrl.endsWith("/") ? baseUrl + "tika" : baseUrl + "/tika";
            String result = restClient.put()
                    .uri(endpoint)
                    .contentType(MediaType.IMAGE_PNG)
                    .header("Accept", MediaType.TEXT_PLAIN_VALUE)
                    .header("X-Tika-OCRLanguage", languages)
                    .body(imageBytes)
                    .retrieve()
                    .body(String.class);
            return result != null ? result.trim() : "";
        }

        private String recognizeViaTesseractCli(byte[] imageBytes, String filename, String languages) {
            String cmd = properties.getSearch().getTesseractCommand();
            if (cmd == null || cmd.isBlank()) {
                throw new IllegalStateException("Commande Tesseract non configurée.");
            }
            String ext = inferExtension(filename);
            Path tempImage = null;
            try {
                tempImage = Files.createTempFile("ged-ocr-", ext);
                Files.write(tempImage, imageBytes);

                ProcessBuilder pb = new ProcessBuilder(List.of(
                        cmd.trim(),
                        tempImage.toAbsolutePath().toString(),
                        "stdout",
                        "-l",
                        languages
                ));
                pb.redirectErrorStream(false);
                Process process = pb.start();

                CompletableFuture<byte[]> stdoutFuture = CompletableFuture.supplyAsync(() -> readStreamSafely(process.getInputStream()));
                CompletableFuture<byte[]> stderrFuture = CompletableFuture.supplyAsync(() -> readStreamSafely(process.getErrorStream()));

                int timeoutSec = Math.max(5, properties.getSearch().getOcrTimeoutSeconds());
                boolean finished = process.waitFor(timeoutSec, TimeUnit.SECONDS);
                if (!finished) {
                    process.destroyForcibly();
                    stdoutFuture.cancel(true);
                    stderrFuture.cancel(true);
                    throw new IllegalStateException("Timeout Tesseract OCR après " + timeoutSec + "s.");
                }
                byte[] stdoutBytes = stdoutFuture.get(5, TimeUnit.SECONDS);
                byte[] stderrBytes = stderrFuture.get(5, TimeUnit.SECONDS);
                int exitCode = process.exitValue();
                if (exitCode != 0) {
                    String errText = new String(stderrBytes, StandardCharsets.UTF_8).trim();
                    throw new IllegalStateException("Échec Tesseract OCR (code " + exitCode + ") : " + errText);
                }
                return new String(stdoutBytes, StandardCharsets.UTF_8).trim();
            } catch (IOException ex) {
                throw new IllegalStateException("Impossible d'exécuter Tesseract OCR : " + ex.getMessage(), ex);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Exécution Tesseract OCR interrompue.", ex);
            } catch (Exception ex) {
                if (ex instanceof RuntimeException re) {
                    throw re;
                }
                throw new IllegalStateException("Erreur de lecture de sortie Tesseract OCR : " + ex.getMessage(), ex);
            } finally {
                if (tempImage != null) {
                    try {
                        Files.deleteIfExists(tempImage);
                    } catch (IOException ignored) {
                        log.debug("Nettoyage fichier temporaire OCR différé : {}", tempImage);
                    }
                }
            }
        }

        private boolean isTesseractCliAvailable() {
            String cmd = properties.getSearch().getTesseractCommand();
            if (cmd == null || cmd.isBlank()) {
                return false;
            }
            try {
                Process p = new ProcessBuilder(List.of(cmd.trim(), "--version"))
                        .redirectErrorStream(true)
                        .start();
                boolean done = p.waitFor(5, TimeUnit.SECONDS);
                if (!done) {
                    p.destroyForcibly();
                    return false;
                }
                return p.exitValue() == 0;
            } catch (Exception ex) {
                return false;
            }
        }

        private static byte[] readStreamSafely(InputStream stream) {
            if (stream == null) {
                return new byte[0];
            }
            try (InputStream in = stream) {
                return in.readAllBytes();
            } catch (IOException ex) {
                return new byte[0];
            }
        }

        private static String sanitizeLanguages(String raw) {
            if (raw == null || raw.isBlank()) {
                return "fra+eng";
            }
            String norm = raw.trim();
            return SAFE_LANG_PATTERN.matcher(norm).matches() ? norm : "fra+eng";
        }

        private static String inferExtension(String filename) {
            if (filename != null) {
                String lower = filename.toLowerCase();
                if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                    return ".jpg";
                }
                if (lower.endsWith(".tif") || lower.endsWith(".tiff")) {
                    return ".tiff";
                }
                if (lower.endsWith(".webp")) {
                    return ".webp";
                }
            }
            return ".png";
        }
    }
}
