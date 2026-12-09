package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.spi.GedPdfConversionPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDMetadata;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;

/**
 * Adaptateur de conversion vers PDF/A-2b appuyé sur Collabora Online ({@code /cool/convert-to/pdf})
 * via Spring {@link RestClient} (sans client HTTP tiers conflictuel).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollaboraPdfConversionAdapter implements GedPdfConversionPort {

    private final GedProperties properties;

    @Override
    public ConvertedPdf convertToPdfA2b(String filename, String sourceMimeType, byte[] sourceBytes) {
        if (sourceBytes == null || sourceBytes.length == 0) {
            throw new GedValidationException("Contenu binaire vide pour la conversion PDF/A-2b.");
        }
        String safeName = GedFileSecurityValidator.sanitizeFilename(filename);
        String pdfFilename = toPdfFilename(safeName);

        String baseUrl = resolveCollaboraBaseUrl();
        if (baseUrl != null) {
            byte[] converted = callCollaboraConvert(baseUrl, safeName, sourceBytes);
            validatePdfStructure(converted);
            // LibreOffice / Collabora produit du PDF/A-2b avec l'option SelectPdfVersion=2.
            return new ConvertedPdf(converted, pdfFilename, true);
        }

        if ("application/pdf".equalsIgnoreCase(sourceMimeType) || looksLikePdf(sourceBytes)) {
            boolean pdfa = validateAndDetectPdfA(sourceBytes);
            return new ConvertedPdf(sourceBytes, pdfFilename, pdfa);
        }

        throw new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Conversion PDF/A-2b impossible : aucune URL Collabora Online configurée pour convertir " + safeName + "."
        );
    }

    private byte[] callCollaboraConvert(String baseUrl, String filename, byte[] sourceBytes) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(30));

        RestClient client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("data", new ByteArrayResource(sourceBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        // FilterData Collabora / LibreOffice : 2 = PDF/A-2b (ISO 19005-2)
        body.add("options", "{\"SelectPdfVersion\":{\"type\":\"long\",\"value\":2}}");

        try {
            byte[] result = client.post()
                    .uri("/cool/convert-to/pdf")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(byte[].class);
            if (result == null || !looksLikePdf(result)) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Réponse PDF/A invalide reçue de Collabora Online.");
            }
            return result;
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("[GED-PDFA] Échec appel conversion Collabora sur {}: {}", baseUrl, ex.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Service de conversion PDF/A-2b Collabora indisponible.", ex);
        }
    }

    private String resolveCollaboraBaseUrl() {
        String candidate = properties.getEditor().getCollaboraDiscoveryUrl();
        if (candidate == null || candidate.isBlank()) {
            candidate = properties.getEditor().getCollaboraPublicUrl();
        }
        if (candidate == null || candidate.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(candidate.trim());
            String scheme = uri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) || uri.getHost() == null) {
                return null;
            }
            return candidate.trim().replaceAll("/+$", "");
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static void validatePdfStructure(byte[] bytes) {
        if (!looksLikePdf(bytes)) {
            throw new GedValidationException("Le flux produit n'est pas un PDF valide (%PDF- manquant).");
        }
        try (PDDocument ignored = Loader.loadPDF(bytes)) {
            // Vérifie l'intégrité structurelle du PDF via PDFBox 3.0.8.
        } catch (IOException ex) {
            throw new GedValidationException("Document PDF structurellement invalide.", ex);
        }
    }

    private static boolean validateAndDetectPdfA(byte[] bytes) {
        if (!looksLikePdf(bytes)) {
            throw new GedValidationException("Contenu binaire non conforme au format PDF.");
        }
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            PDMetadata xmp = doc.getDocumentCatalog().getMetadata();
            if (xmp == null) {
                return false;
            }
            try (var in = xmp.exportXMPMetadata()) {
                String xml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                return xml.contains("pdfaid:part") && (xml.contains(">1<") || xml.contains(">2<") || xml.contains(">3<"));
            }
        } catch (IOException ex) {
            throw new GedValidationException("Impossible d'analyser le PDF fourni.", ex);
        }
    }

    private static boolean looksLikePdf(byte[] bytes) {
        return bytes != null && bytes.length >= 5
                && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
    }

    private static String toPdfFilename(String filename) {
        int dot = filename.lastIndexOf('.');
        String stem = dot > 0 ? filename.substring(0, dot) : filename;
        if (stem.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return stem;
        }
        return stem + ".pdf";
    }
}
