package com.sodepa.erp.ged.core.courrier.application;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import lombok.extern.slf4j.Slf4j;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.FontFactory;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.Rectangle;
import org.openpdf.text.Utilities;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Générateur de documents PDF GEC via OpenPDF 3.0 et codes QR vectoriels ZXing 3.5 :
 * <ul>
 *   <li>Bordereau de transmission A4 (avec QR de suivi et cadre d'émargement)</li>
 *   <li>Étiquette d'enregistrement courrier 100×50 mm (avec chrono, sens, priorité et QR code)</li>
 * </ul>
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
public class GecPdfGeneratorService {

    private static final Color NAVY = new Color(15, 41, 66);
    private static final Color SLATE_BG = new Color(241, 245, 249);
    private static final Color BORDER_GRAY = new Color(203, 213, 225);
    private static final Color TEXT_MUTED = new Color(71, 85, 105);

    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] generateBordereauPdf(
            GecBordereauEntity bordereau,
            List<GecCourrierEntity> courriers,
            String qrPayload
    ) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 36, 40);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, Color.WHITE);
            Font subtitleFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.WHITE);
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, NAVY);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);
            Font mutedFont = FontFactory.getFont(FontFactory.HELVETICA, 8, TEXT_MUTED);
            Font thFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 8.5f, Color.WHITE);

            // En-tête SODEPA + QR Code
            PdfPTable header = new PdfPTable(new float[]{4.2f, 1.3f});
            header.setWidthPercentage(100);

            PdfPCell bannerCell = new PdfPCell();
            bannerCell.setBackgroundColor(NAVY);
            bannerCell.setPadding(12);
            bannerCell.setBorder(Rectangle.NO_BORDER);
            bannerCell.addElement(new Paragraph("SODEPA — SERVICE COURRIER (GEC)", subtitleFont));
            Paragraph titleP = new Paragraph("BORDEREAU DE TRANSMISSION N° " + bordereau.getNumeroBordereau(), titleFont);
            titleP.setSpacingBefore(3);
            bannerCell.addElement(titleP);
            String destUnit = bordereau.getUniteDestinataireCode() != null
                    ? bordereau.getUniteDestinataireCode()
                    : "EXPOSITION EXTERNE";
            Paragraph metaP = new Paragraph(
                    "Type : " + bordereau.getTypeBordereau()
                            + "  |  Destinataire : " + destUnit
                            + "  |  Émis le : " + TS_FMT.format(bordereau.getGenereLe()),
                    subtitleFont
            );
            metaP.setSpacingBefore(5);
            bannerCell.addElement(metaP);
            header.addCell(bannerCell);

            PdfPCell qrHolderCell = new PdfPCell(new Phrase(" "));
            qrHolderCell.setBorderColor(BORDER_GRAY);
            qrHolderCell.setMinimumHeight(76);
            qrHolderCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            qrHolderCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            header.addCell(qrHolderCell);

            doc.add(header);

            // Dessin du QR code vectoriel en haut à droite (sous la marge droite)
            String safePayload = (qrPayload != null && !qrPayload.isBlank())
                    ? qrPayload
                    : "SODEPA-GEC|BT|" + bordereau.getNumeroBordereau();
            float qrSize = 62f;
            float qrX = PageSize.A4.getWidth() - 36f - qrSize - 6f;
            float qrY = PageSize.A4.getHeight() - 36f - qrSize - 7f;
            drawVectorQrCode(writer.getDirectContent(), safePayload, qrX, qrY, qrSize);

            Paragraph infoSummary = new Paragraph(
                    "Nombre de pièces transmises : " + courriers.size()
                            + "   |   Statut remise : " + bordereau.getStatutRemise(),
                    labelFont
            );
            infoSummary.setSpacingBefore(12);
            infoSummary.setSpacingAfter(8);
            doc.add(infoSummary);

            // Tableau des courriers
            PdfPTable table = new PdfPTable(new float[]{1.9f, 0.9f, 2.7f, 2.0f, 1.0f, 1.1f});
            table.setWidthPercentage(100);
            addHeaderCell(table, "N° Registre", thFont);
            addHeaderCell(table, "Sens", thFont);
            addHeaderCell(table, "Objet / Titre", thFont);
            addHeaderCell(table, "Correspondant", thFont);
            addHeaderCell(table, "Priorité", thFont);
            addHeaderCell(table, "Date", thFont);

            for (int i = 0; i < courriers.size(); i++) {
                GecCourrierEntity c = courriers.get(i);
                Color rowBg = (i % 2 == 1) ? SLATE_BG : Color.WHITE;
                addBodyCell(table, safe(c.getNumeroRegistre()), bodyFont, rowBg);
                addBodyCell(table, c.getSens().name(), bodyFont, rowBg);
                addBodyCell(table, safe(c.getDocument().getTitre()), bodyFont, rowBg);
                String corresp = c.getCorrespondant() != null
                        ? c.getCorrespondant().getRaisonSociale()
                        : safe(c.getDocument().getUniteEmettriceCode());
                addBodyCell(table, corresp, bodyFont, rowBg);
                addBodyCell(table, safe(c.getPriorite()), bodyFont, rowBg);
                String dateStr = c.getDateReceptionEnvoi() != null
                        ? DATE_FMT.format(c.getDateReceptionEnvoi())
                        : "-";
                addBodyCell(table, dateStr, bodyFont, rowBg);
            }
            doc.add(table);

            // Bloc d'émargement physique
            PdfPTable ackTable = new PdfPTable(new float[]{1f, 1f});
            ackTable.setWidthPercentage(100);
            ackTable.setSpacingBefore(18);

            PdfPCell agentCell = new PdfPCell();
            agentCell.setBorderColor(BORDER_GRAY);
            agentCell.setPadding(10);
            agentCell.setMinimumHeight(70);
            agentCell.addElement(new Paragraph("Service Courrier émetteur", labelFont));
            agentCell.addElement(new Paragraph("Visa & Cachet GEC :", mutedFont));
            ackTable.addCell(agentCell);

            PdfPCell destCell = new PdfPCell();
            destCell.setBorderColor(BORDER_GRAY);
            destCell.setPadding(10);
            destCell.setMinimumHeight(70);
            destCell.addElement(new Paragraph("Accusé de réception (" + destUnit + ")", labelFont));
            destCell.addElement(new Paragraph("Reçu conforme le : ____/____/20____\nNom, Poste & Signature :", mutedFont));
            ackTable.addCell(destCell);

            doc.add(ackTable);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération du bordereau PDF OpenPDF.", ex);
        }
    }

    /**
     * Génère une étiquette thermique/code-barres compacte 100×50 mm avec QR code vectoriel.
     */
    public byte[] generateEtiquetteCourrierPdf(GecCourrierEntity courrier, String qrPayload) {
        float widthPt = Utilities.millimetersToPoints(100f);
        float heightPt = Utilities.millimetersToPoints(50f);
        Rectangle labelSize = new Rectangle(widthPt, heightPt);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(labelSize, 10, 10, 8, 8);
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            doc.open();

            Font smallBold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 7.5f, NAVY);
            Font chronoFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, Color.BLACK);
            Font infoFont = FontFactory.getFont(FontFactory.HELVETICA, 7.5f, TEXT_MUTED);
            Font titreFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);

            PdfPTable layout = new PdfPTable(new float[]{2.5f, 1.15f});
            layout.setWidthPercentage(100);

            PdfPCell left = new PdfPCell();
            left.setBorder(Rectangle.NO_BORDER);
            left.setPaddingRight(6);
            left.addElement(new Paragraph("SODEPA — SERVICE COURRIER (GEC)", smallBold));

            Paragraph chronoP = new Paragraph(safe(courrier.getNumeroRegistre()), chronoFont);
            chronoP.setSpacingBefore(3);
            chronoP.setSpacingAfter(3);
            left.addElement(chronoP);

            String dateRec = courrier.getDateReceptionEnvoi() != null
                    ? DATE_FMT.format(courrier.getDateReceptionEnvoi())
                    : "-";
            left.addElement(new Paragraph(
                    "Sens : " + courrier.getSens().name() + " | Priorité : " + safe(courrier.getPriorite()),
                    infoFont));
            left.addElement(new Paragraph("Date : " + dateRec + " | Unité : " + safe(courrier.getDocument().getUniteEmettriceCode()), infoFont));

            String rawTitle = safe(courrier.getDocument().getTitre());
            String clipped = rawTitle.length() > 68 ? rawTitle.substring(0, 65) + "..." : rawTitle;
            Paragraph titreP = new Paragraph(clipped, titreFont);
            titreP.setSpacingBefore(4);
            left.addElement(titreP);
            layout.addCell(left);

            PdfPCell right = new PdfPCell(new Phrase(" "));
            right.setBorder(Rectangle.NO_BORDER);
            right.setMinimumHeight(88);
            layout.addCell(right);

            doc.add(layout);

            String safePayload = (qrPayload != null && !qrPayload.isBlank())
                    ? qrPayload
                    : "SODEPA-GEC|" + courrier.getNumeroRegistre() + "|" + courrier.getId();
            float qrSize = 72f;
            float qrX = widthPt - 10f - qrSize;
            float qrY = (heightPt - qrSize) / 2f;
            drawVectorQrCode(writer.getDirectContent(), safePayload, qrX, qrY, qrSize);

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur lors de la génération de l'étiquette PDF GEC.", ex);
        }
    }

    private static void drawVectorQrCode(
            PdfContentByte cb,
            String payload,
            float originX,
            float originY,
            float boxSizePt
    ) throws WriterException {
        QRCodeWriter qrWriter = new QRCodeWriter();
        Map<EncodeHintType, Object> hints = Map.of(
                EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN, 1
        );
        BitMatrix matrix = qrWriter.encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints);
        int cols = matrix.getWidth();
        int rows = matrix.getHeight();
        float cellW = boxSizePt / Math.max(1, cols);
        float cellH = boxSizePt / Math.max(1, rows);

        cb.saveState();
        cb.setRGBColorFill(15, 41, 66);
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                if (matrix.get(col, row)) {
                    float rectX = originX + col * cellW;
                    float rectY = originY + (rows - 1 - row) * cellH;
                    cb.rectangle(rectX, rectY, cellW, cellH);
                }
            }
        }
        cb.fill();
        cb.restoreState();
    }

    private static void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(NAVY);
        cell.setBorderColor(NAVY);
        cell.setPadding(6);
        table.addCell(cell);
    }

    private static void addBodyCell(PdfPTable table, String text, Font font, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER_GRAY);
        cell.setPadding(5);
        table.addCell(cell);
    }

    private static String safe(String val) {
        return val != null ? val : "";
    }
}
