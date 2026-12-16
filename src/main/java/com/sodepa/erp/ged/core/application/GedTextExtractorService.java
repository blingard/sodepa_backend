package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Service d'extraction de texte multi-formats (PDF natif via PDFBox, Office OpenXML via POI 6,
 * textes bruts et images/PDF scannés via {@link GedOcrEngine} en {@code fra+eng}).
 */
@Service
@Slf4j
public class GedTextExtractorService {

    private static final int MIN_NATIVE_PDF_NON_WHITESPACE_CHARS = 25;
    private static final Set<String> IMAGE_MIMES = Set.of(
            "image/png", "image/jpeg", "image/jpg", "image/tiff", "image/webp"
    );

    private final GedProperties properties;
    private final GedOcrEngine ocrEngine;

    @Autowired
    public GedTextExtractorService(GedProperties properties, GedOcrEngine ocrEngine) {
        this.properties = properties;
        this.ocrEngine = ocrEngine;
    }

    public GedTextExtractorService(GedProperties properties) {
        this(properties, new GedOcrEngine.CompositeGedOcrEngine(properties));
    }

    public record ExtractionResult(
            String text,
            String statutOcr,
            boolean usedOcr
    ) {
    }

    public ExtractionResult extractText(byte[] bytes, String filename, String mimeType) {
        if (bytes == null || bytes.length == 0) {
            return new ExtractionResult("", "NON_REQUIS", false);
        }
        String lowerName = filename != null ? filename.toLowerCase(Locale.ROOT) : "";
        String lowerMime = mimeType != null ? mimeType.toLowerCase(Locale.ROOT) : "";

        try {
            if ("application/pdf".equals(lowerMime) || lowerName.endsWith(".pdf")) {
                return extractPdf(bytes);
            }
            if (lowerMime.contains("wordprocessingml") || lowerName.endsWith(".docx")) {
                return finishNative(extractDocx(bytes));
            }
            if (lowerMime.contains("spreadsheetml") || lowerName.endsWith(".xlsx")) {
                return finishNative(extractXlsx(bytes));
            }
            if (lowerMime.contains("presentationml") || lowerName.endsWith(".pptx")) {
                return finishNative(extractPptx(bytes));
            }
            if (lowerMime.startsWith("text/")
                    || "application/json".equals(lowerMime)
                    || "application/xml".equals(lowerMime)
                    || lowerName.endsWith(".txt")
                    || lowerName.endsWith(".csv")
                    || lowerName.endsWith(".json")
                    || lowerName.endsWith(".xml")) {
                return finishNative(new String(bytes, StandardCharsets.UTF_8));
            }
            if (IMAGE_MIMES.contains(lowerMime)
                    || lowerName.endsWith(".png")
                    || lowerName.endsWith(".jpg")
                    || lowerName.endsWith(".jpeg")
                    || lowerName.endsWith(".tif")
                    || lowerName.endsWith(".tiff")
                    || lowerName.endsWith(".webp")) {
                if (!properties.getSearch().isOcrEnabled()) {
                    return new ExtractionResult("", "NON_REQUIS", false);
                }
                String recognized = ocrEngine.recognizeImage(
                        bytes,
                        filename,
                        properties.getSearch().getOcrLanguages()
                );
                return new ExtractionResult(truncate(recognized), "TERMINE", true);
            }
            return new ExtractionResult("", "NON_REQUIS", false);
        } catch (IOException ex) {
            throw new IllegalStateException("Erreur d'extraction textuelle du document : " + ex.getMessage(), ex);
        }
    }

    private ExtractionResult extractPdf(byte[] bytes) throws IOException {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String nativeText = stripper.getText(doc);
            int nonWs = countNonWhitespace(nativeText);

            if (nonWs >= MIN_NATIVE_PDF_NON_WHITESPACE_CHARS) {
                return finishNative(nativeText);
            }

            boolean ocrEnabled = properties.getSearch().isOcrEnabled();
            if (ocrEnabled && ocrEngine.isAvailable()) {
                String ocrText = rasterizeAndRecognizePdf(doc);
                String combined = nonWs > 0 && !ocrText.isBlank()
                        ? nativeText.trim() + "\n" + ocrText.trim()
                        : (!ocrText.isBlank() ? ocrText : nativeText);
                return new ExtractionResult(truncate(combined), "TERMINE", !ocrText.isBlank());
            }

            if (nonWs > 0) {
                // PDF natif court sans moteur OCR requis/disponible
                return finishNative(nativeText);
            }
            if (ocrEnabled) {
                throw new IllegalStateException(
                        "PDF sans couche texte native et aucun moteur OCR (Tika/Tesseract) disponible.");
            }
            return new ExtractionResult("", "NON_REQUIS", false);
        }
    }

    private String rasterizeAndRecognizePdf(PDDocument doc) throws IOException {
        PDFRenderer renderer = new PDFRenderer(doc);
        int maxPages = Math.min(doc.getNumberOfPages(), Math.max(1, properties.getSearch().getMaxOcrPages()));
        float dpi = properties.getSearch().getOcrDpi();
        String languages = properties.getSearch().getOcrLanguages();

        StringBuilder sb = new StringBuilder();
        for (int page = 0; page < maxPages; page++) {
            BufferedImage image = renderer.renderImageWithDPI(page, dpi, ImageType.RGB);
            try (ByteArrayOutputStream pngOut = new ByteArrayOutputStream()) {
                ImageIO.write(image, "png", pngOut);
                String pageText = ocrEngine.recognizeImage(pngOut.toByteArray(), "page-" + page + ".png", languages);
                if (pageText != null && !pageText.isBlank()) {
                    if (!sb.isEmpty()) {
                        sb.append('\n');
                    }
                    sb.append(pageText.trim());
                }
            }
        }
        return sb.toString();
    }

    private static String extractDocx(byte[] bytes) throws IOException {
        try (XWPFDocument docx = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(docx)) {
            return extractor.getText();
        }
    }

    private static String extractXlsx(byte[] bytes) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            DataFormatter formatter = new DataFormatter(Locale.FRENCH);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Sheet sheet = wb.getSheetAt(i);
                sb.append(sheet.getSheetName()).append('\n');
                for (Row row : sheet) {
                    row.forEach(cell -> {
                        String val = formatter.formatCellValue(cell);
                        if (val != null && !val.isBlank()) {
                            sb.append(val.trim()).append(' ');
                        }
                    });
                    sb.append('\n');
                }
            }
            return sb.toString();
        }
    }

    private static String extractPptx(byte[] bytes) throws IOException {
        try (XMLSlideShow ppt = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            for (XSLFSlide slide : ppt.getSlides()) {
                for (XSLFShape shape : slide.getShapes()) {
                    if (shape instanceof XSLFTextShape textShape) {
                        String text = textShape.getText();
                        if (text != null && !text.isBlank()) {
                            sb.append(text.trim()).append('\n');
                        }
                    }
                }
            }
            return sb.toString();
        }
    }

    private ExtractionResult finishNative(String rawText) {
        return new ExtractionResult(truncate(rawText), "TERMINE", false);
    }

    private String truncate(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String trimmed = raw.trim();
        int max = Math.max(1000, properties.getSearch().getMaxExtractedChars());
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    private static int countNonWhitespace(String s) {
        if (s == null || s.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isWhitespace(s.charAt(i))) {
                count++;
            }
        }
        return count;
    }
}
