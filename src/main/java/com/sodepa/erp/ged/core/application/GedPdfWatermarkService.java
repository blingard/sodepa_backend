package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.GedValidationException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Service d'apposition d'un filigrane dynamique diagonal semi-transparent sur les PDF
 * lors des téléchargements internes de documents confidentiels ou en cours de rédaction.
 */
@Service
public class GedPdfWatermarkService {

    public byte[] applyDiagonalWatermark(byte[] pdfBytes, String watermarkLine) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new GedValidationException("Flux PDF vide pour le filigranage.");
        }
        String safeText = InternalPadesSignatureAdapter.sanitizeWinAnsi(watermarkLine, 120);

        try (PDDocument document = Loader.loadPDF(pdfBytes);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            for (PDPage page : document.getPages()) {
                PDRectangle box = page.getCropBox() != null ? page.getCropBox() : page.getMediaBox();
                float pageWidth = box.getWidth();
                float pageHeight = box.getHeight();
                float fontSize = Math.clamp(pageWidth / 28f, 12f, 22f);
                float textWidth = (font.getStringWidth(safeText) / 1000f) * fontSize;

                double angleRad = Math.toRadians(38);
                float centerX = box.getLowerLeftX() + (pageWidth / 2f);
                float centerY = box.getLowerLeftY() + (pageHeight / 2f);
                float startX = centerX - (float) (Math.cos(angleRad) * (textWidth / 2f));
                float startY = centerY - (float) (Math.sin(angleRad) * (textWidth / 2f));

                try (PDPageContentStream cs = new PDPageContentStream(
                        document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                    PDExtendedGraphicsState gs = new PDExtendedGraphicsState();
                    gs.setNonStrokingAlphaConstant(0.22f);
                    cs.setGraphicsStateParameters(gs);
                    cs.setNonStrokingColor(new Color(148, 27, 47));

                    // Bande centrale et rappels haut/bas
                    for (float offsetY : new float[]{0f, pageHeight * 0.28f, -pageHeight * 0.28f}) {
                        cs.beginText();
                        cs.setFont(font, fontSize);
                        cs.setTextMatrix(Matrix.getRotateInstance(angleRad, startX, startY + offsetY));
                        cs.showText(safeText);
                        cs.endText();
                    }
                }
            }

            document.save(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Impossible d'appliquer le filigrane de confidentialité sur le PDF.", ex);
        }
    }
}
