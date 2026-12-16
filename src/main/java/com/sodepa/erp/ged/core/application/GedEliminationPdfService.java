package com.sodepa.erp.ged.core.application;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedBordereauEliminationItemEntity;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Générateur de certificats et bordereaux réglementaires d'élimination SAE (NF Z42-013) via OpenPDF + QR Code.
 */
@Service
public class GedEliminationPdfService {

    private static final Color NAVY = new Color(15, 41, 66);
    private static final Color SLATE_BG = new Color(241, 245, 249);
    private static final Color BORDER_GRAY = new Color(203, 213, 225);
    private static final DateTimeFormatter TS_UTC =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] generateBordereauPdf(
            GedBordereauEliminationEntity bordereau,
            List<GedBordereauEliminationItemEntity> items
    ) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 34, 34, 34, 36);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();

            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.WHITE);
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 13.5f, Color.WHITE);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, NAVY);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 8.5f, Color.BLACK);
            Font thFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8f, Color.WHITE);

            PdfPTable header = new PdfPTable(new float[]{4.2f, 1.2f});
            header.setWidthPercentage(100);
            PdfPCell banner = new PdfPCell();
            banner.setBackgroundColor(NAVY);
            banner.setPadding(11);
            banner.setBorder(Rectangle.NO_BORDER);
            banner.addElement(new Paragraph("SODEPA — SYSTÈME D'ARCHIVAGE ÉLECTRONIQUE (SAE NF Z42-013)", subFont));
            Paragraph titleP = new Paragraph("BORDEREAU D'ÉLIMINATION N° " + safe(bordereau.getNumeroBordereau()), titleFont);
            titleP.setSpacingBefore(3);
            banner.addElement(titleP);
            Paragraph metaP = new Paragraph(
                    "Statut : " + bordereau.getStatut().name()
                            + "  |  Documents : " + bordereau.getNbDocuments()
                            + "  |  Versions purgées : " + bordereau.getNbVersionsPurgees(),
                    subFont
            );
            metaP.setSpacingBefore(3);
            banner.addElement(metaP);
            header.addCell(banner);

            PdfPCell qrPlaceholder = new PdfPCell(new Phrase(" "));
            qrPlaceholder.setBorder(Rectangle.BOX);
            qrPlaceholder.setBorderColor(BORDER_GRAY);
            qrPlaceholder.setMinimumHeight(68);
            header.addCell(qrPlaceholder);
            header.setSpacingAfter(10);
            doc.add(header);

            PdfPTable summary = new PdfPTable(new float[]{1.5f, 3.5f});
            summary.setWidthPercentage(100);
            summary.setSpacingAfter(10);
            addMetaRow(summary, "Motif d'élimination", safe(bordereau.getMotif()), labelFont, bodyFont);
            addMetaRow(summary, "Maker (Initiateur)", formatActor(bordereau.getMakerId(), bordereau.getMakerNom()), labelFont, bodyFont);
            addMetaRow(summary, "Checker (Validateur)", formatActor(bordereau.getCheckerId(), bordereau.getCheckerNom()), labelFont, bodyFont);
            addMetaRow(summary, "Créé le / Décidé le",
                    TS_UTC.format(bordereau.getCreeLe()) + "  /  "
                            + (bordereau.getDecideLe() != null ? TS_UTC.format(bordereau.getDecideLe()) : "En attente"),
                    labelFont, bodyFont);
            if (bordereau.getMotifDecisionChecker() != null && !bordereau.getMotifDecisionChecker().isBlank()) {
                addMetaRow(summary, "Décision Checker", bordereau.getMotifDecisionChecker(), labelFont, bodyFont);
            }
            doc.add(summary);

            PdfPTable table = new PdfPTable(new float[]{1.8f, 2.5f, 1.3f, 1.1f, 0.8f, 1.4f});
            table.setWidthPercentage(100);
            table.setSpacingAfter(12);
            for (String col : List.of("Chrono", "Intitulé du document", "Type", "Fin DUA", "Ver.", "Empreinte SHA-256")) {
                PdfPCell th = new PdfPCell(new Phrase(col, thFont));
                th.setBackgroundColor(NAVY);
                th.setPadding(5);
                th.setBorderColor(BORDER_GRAY);
                table.addCell(th);
            }

            boolean alt = false;
            for (GedBordereauEliminationItemEntity item : items) {
                Color bg = alt ? SLATE_BG : Color.WHITE;
                alt = !alt;
                addCell(table, safe(item.getNumeroChrono()), bodyFont, bg);
                addCell(table, clip(safe(item.getTitre()), 80), bodyFont, bg);
                addCell(table, safe(item.getTypeDocumentCode()), bodyFont, bg);
                addCell(table, item.getDateFinDua() != null ? DATE_FMT.format(item.getDateFinDua()) : "-", bodyFont, bg);
                addCell(table, String.valueOf(item.getNbVersions()), bodyFont, bg);
                addCell(table, shortSha(item.getSha256DerniereVersion()), bodyFont, bg);
            }
            doc.add(table);

            PdfPTable visas = new PdfPTable(new float[]{1f, 1f});
            visas.setWidthPercentage(100);
            addVisaCell(visas, "Visa Maker (Proposition)", formatActor(bordereau.getMakerId(), bordereau.getMakerNom()), labelFont, bodyFont);
            addVisaCell(visas, "Visa Checker (4-Yeux / Exécution)", formatActor(bordereau.getCheckerId(), bordereau.getCheckerNom()), labelFont, bodyFont);
            doc.add(visas);

            String qrPayload = "SAE-ELIM|" + safe(bordereau.getNumeroBordereau())
                    + "|" + bordereau.getStatut().name()
                    + "|M=" + safe(bordereau.getMakerId())
                    + "|C=" + safe(bordereau.getCheckerId());
            float pageW = doc.getPageSize().getWidth();
            float pageH = doc.getPageSize().getHeight();
            drawVectorQrCode(writer.getDirectContent(), qrPayload, pageW - 94f, pageH - 96f, 56f);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible de générer le bordereau d'élimination PDF SAE.", ex);
        }
    }

    private static void addMetaRow(PdfPTable table, String key, String value, Font keyFont, Font valFont) {
        PdfPCell kCell = new PdfPCell(new Phrase(key, keyFont));
        kCell.setBackgroundColor(SLATE_BG);
        kCell.setPadding(5);
        kCell.setBorderColor(BORDER_GRAY);
        PdfPCell vCell = new PdfPCell(new Phrase(value, valFont));
        vCell.setPadding(5);
        vCell.setBorderColor(BORDER_GRAY);
        table.addCell(kCell);
        table.addCell(vCell);
    }

    private static void addCell(PdfPTable table, String text, Font font, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setPadding(4.5f);
        cell.setBorderColor(BORDER_GRAY);
        table.addCell(cell);
    }

    private static void addVisaCell(PdfPTable table, String title, String actor, Font titleFont, Font bodyFont) {
        PdfPCell cell = new PdfPCell();
        cell.setPadding(8);
        cell.setMinimumHeight(54);
        cell.setBorderColor(BORDER_GRAY);
        Paragraph p1 = new Paragraph(title, titleFont);
        Paragraph p2 = new Paragraph(actor, bodyFont);
        p2.setSpacingBefore(6);
        cell.addElement(p1);
        cell.addElement(p2);
        cell.setHorizontalAlignment(Element.ALIGN_LEFT);
        table.addCell(cell);
    }

    private static void drawVectorQrCode(
            PdfContentByte cb,
            String payload,
            float originX,
            float originY,
            float boxSizePt
    ) throws WriterException {
        BitMatrix matrix = new QRCodeWriter().encode(
                payload,
                BarcodeFormat.QR_CODE,
                0,
                0,
                Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 1)
        );
        int cols = matrix.getWidth();
        int rows = matrix.getHeight();
        float cellW = boxSizePt / Math.max(1, cols);
        float cellH = boxSizePt / Math.max(1, rows);

        cb.saveState();
        cb.setRGBColorFill(15, 41, 66);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                if (matrix.get(col, row)) {
                    cb.rectangle(originX + col * cellW, originY + (rows - 1 - row) * cellH, cellW, cellH);
                }
            }
        }
        cb.fill();
        cb.restoreState();
    }

    private static String formatActor(String id, String nom) {
        if (id == null || id.isBlank()) {
            return "En attente de décision";
        }
        return (nom != null && !nom.isBlank()) ? nom + " (" + id + ")" : id;
    }

    private static String safe(String v) {
        return v == null || v.isBlank() ? "-" : v;
    }

    private static String clip(String v, int max) {
        return v.length() <= max ? v : v.substring(0, max - 3) + "...";
    }

    private static String shortSha(String sha) {
        if (sha == null || sha.isBlank()) {
            return "-";
        }
        return sha.length() <= 14 ? sha : sha.substring(0, 14) + "...";
    }
}
