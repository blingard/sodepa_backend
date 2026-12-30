package com.sodepa.erp.budgetaire.commun.export;

import com.sodepa.erp.budgetaire.BudgetaireConfiguration;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.openpdf.text.Document;
import org.openpdf.text.DocumentException;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfPageEventHelper;
import org.openpdf.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Produit un classeur Excel ou un PDF à partir d'un {@link TableauExport}.
 *
 * <p>
 * Premier export du projet, choisi côté serveur pour que le fichier soit le
 * même pour tous et date de son édition : le budget doit pouvoir justifier
 * chaque chiffre devant le DG, la DCAI ou un auditeur (US-BUD-114). Les
 * états du budget passeront par ici.
 * </p>
 *
 * <p>
 * Excel reçoit des nombres et des dates véritables (filtrables, sommables),
 * mis en forme par le classeur. Le PDF, en A4 paysage, répète l'en-tête du
 * tableau à chaque page et numérote les pages. La police standard Helvetica
 * couvre le français ; les espaces fines insécables, qu'elle ne connaît pas,
 * deviennent des espaces insécables.
 * </p>
 */
@Component
public class ExportTableaux {

    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter JOUR_HEURE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color GRIS_ENTETE = new Color(0xE8, 0xEC, 0xF1);

    public byte[] produire(TableauExport tableau, FormatExport format) {
        return produire(List.of(tableau), format);
    }

    /** Plusieurs tableaux dans un fichier : une feuille chacun en Excel, à la suite en PDF. */
    public byte[] produire(List<TableauExport> tableaux, FormatExport format) {
        return switch (format) {
            case XLSX -> excel(tableaux);
            case PDF -> pdf(tableaux);
        };
    }

    // ─── Excel ──────────────────────────────────────────────────────────────

    private byte[] excel(List<TableauExport> tableaux) {
        // Les lignes s'écrivent au fil de l'eau : un classeur de 25 000 lignes ne tient pas en mémoire.
        try (SXSSFWorkbook classeur = new SXSSFWorkbook(200); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Font gras = classeur.createFont();
            gras.setBold(true);
            org.apache.poi.ss.usermodel.Font grand = classeur.createFont();
            grand.setBold(true);
            grand.setFontHeightInPoints((short) 14);

            CellStyle styleTitre = classeur.createCellStyle();
            styleTitre.setFont(grand);
            CellStyle styleEntete = classeur.createCellStyle();
            styleEntete.setFont(gras);
            styleEntete.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            styleEntete.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            styleEntete.setBorderBottom(BorderStyle.THIN);
            CellStyle styleMontant = classeur.createCellStyle();
            styleMontant.setDataFormat(classeur.createDataFormat().getFormat("#,##0"));
            styleMontant.setAlignment(HorizontalAlignment.RIGHT);
            CellStyle styleTaux = classeur.createCellStyle();
            styleTaux.setDataFormat(classeur.createDataFormat().getFormat("0.0# %"));
            styleTaux.setAlignment(HorizontalAlignment.RIGHT);
            CellStyle styleJour = classeur.createCellStyle();
            styleJour.setDataFormat(classeur.createDataFormat().getFormat("dd/mm/yyyy"));
            CellStyle styleJourHeure = classeur.createCellStyle();
            styleJourHeure.setDataFormat(classeur.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));

            for (TableauExport tableau : tableaux) {
                Sheet feuille = classeur.createSheet(WorkbookUtil.createSafeSheetName(tableau.titre()));
                int nbColonnes = tableau.colonnes().size();
                int numero = 0;
                Row titre = feuille.createRow(numero++);
                Cell celluleTitre = titre.createCell(0);
                celluleTitre.setCellValue(tableau.titre());
                celluleTitre.setCellStyle(styleTitre);
                for (String ligne : tableau.contexte()) {
                    feuille.createRow(numero++).createCell(0).setCellValue(ligne);
                }
                numero++;

                int ligneEntete = numero;
                Row entete = feuille.createRow(numero++);
                for (int c = 0; c < nbColonnes; c++) {
                    ColonneExport colonne = tableau.colonnes().get(c);
                    Cell cellule = entete.createCell(c);
                    cellule.setCellValue(colonne.libelle());
                    cellule.setCellStyle(styleEntete);
                    feuille.setColumnWidth(c, Math.min(255, colonne.largeur() + 2) * 256);
                }

                for (List<Object> valeurs : tableau.lignes()) {
                    Row ligne = feuille.createRow(numero++);
                    for (int c = 0; c < nbColonnes; c++) {
                        Object valeur = c < valeurs.size() ? valeurs.get(c) : null;
                        if (valeur == null) {
                            continue;
                        }
                        Cell cellule = ligne.createCell(c);
                        switch (tableau.colonnes().get(c).nature()) {
                            case MONTANT -> {
                                cellule.setCellValue(((Number) valeur).doubleValue());
                                cellule.setCellStyle(styleMontant);
                            }
                            case TAUX -> {
                                cellule.setCellValue(((Number) valeur).doubleValue() / 100);
                                cellule.setCellStyle(styleTaux);
                            }
                            case DATE -> {
                                cellule.setCellValue((LocalDate) valeur);
                                cellule.setCellStyle(styleJour);
                            }
                            case DATE_HEURE -> {
                                cellule.setCellValue(heureDeDouala((Instant) valeur));
                                cellule.setCellStyle(styleJourHeure);
                            }
                            case TEXTE -> cellule.setCellValue(valeur.toString());
                        }
                    }
                }

                feuille.createFreezePane(0, ligneEntete + 1);
                if (!tableau.lignes().isEmpty()) {
                    feuille.setAutoFilter(new CellRangeAddress(ligneEntete, numero - 1, 0, nbColonnes - 1));
                }
            }
            classeur.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Classeur Excel non produit", e);
        }
    }

    // ─── PDF ────────────────────────────────────────────────────────────────

    private byte[] pdf(List<TableauExport> tableaux) {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 28, 28, 28, 36);
        try {
            PdfWriter ecrivain = PdfWriter.getInstance(document, sortie);
            ecrivain.setPageEvent(new NumeroDePage());
            document.addTitle(pdfTexte(tableaux.getFirst().titre()));
            document.addCreator("ERP SODEPA");
            document.open();

            for (TableauExport tableau : tableaux) {
                ajouter(document, tableau, tableau == tableaux.getFirst() ? 14 : 11);
            }
            document.close();
            return sortie.toByteArray();
        } catch (DocumentException e) {
            throw new IllegalStateException("PDF non produit", e);
        }
    }

    private static void ajouter(Document document, TableauExport tableau, int tailleDuTitre) throws DocumentException {
        Paragraph titre = new Paragraph(pdfTexte(tableau.titre()), new Font(Font.HELVETICA, tailleDuTitre, Font.BOLD));
        titre.setSpacingBefore(tailleDuTitre == 14 ? 0 : 14);
        document.add(titre);
        Font contexte = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
        for (String ligne : tableau.contexte()) {
            document.add(new Paragraph(pdfTexte(ligne), contexte));
        }
        document.add(new Paragraph(" "));

        List<ColonneExport> colonnes = tableau.colonnes();
        if (colonnes.isEmpty()) {
            return; // page de garde : OpenPDF refuse un tableau sans colonne
        }
        PdfPTable table = new PdfPTable(colonnes.size());
        table.setWidthPercentage(100);
        float[] largeurs = new float[colonnes.size()];
        for (int c = 0; c < colonnes.size(); c++) {
            largeurs[c] = colonnes.get(c).largeur();
        }
        table.setWidths(largeurs);
        table.setHeaderRows(1);

        Font fontEntete = new Font(Font.HELVETICA, 8, Font.BOLD);
        for (ColonneExport colonne : colonnes) {
            PdfPCell cellule = new PdfPCell(new Phrase(pdfTexte(colonne.libelle()), fontEntete));
            cellule.setBackgroundColor(GRIS_ENTETE);
            cellule.setPadding(4);
            cellule.setHorizontalAlignment(chiffre(colonne.nature())
                    ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
            table.addCell(cellule);
        }
        Font fontCellule = new Font(Font.HELVETICA, 8, Font.NORMAL);
        for (List<Object> valeurs : tableau.lignes()) {
            for (int c = 0; c < colonnes.size(); c++) {
                Object valeur = c < valeurs.size() ? valeurs.get(c) : null;
                ColonneExport colonne = colonnes.get(c);
                PdfPCell cellule = new PdfPCell(new Phrase(pdfTexte(texte(valeur, colonne.nature())), fontCellule));
                cellule.setPadding(3);
                cellule.setHorizontalAlignment(chiffre(colonne.nature())
                        ? Element.ALIGN_RIGHT : Element.ALIGN_LEFT);
                table.addCell(cellule);
            }
        }
        if (tableau.lignes().isEmpty()) {
            PdfPCell vide = new PdfPCell(new Phrase("Aucune ligne.", fontCellule));
            vide.setColspan(colonnes.size());
            vide.setPadding(4);
            table.addCell(vide);
        }
        document.add(table);
    }

    /** « Page n », en bas à droite de chaque page. */
    public static class NumeroDePage extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter ecrivain, Document document) {
            ColumnText.showTextAligned(ecrivain.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("Page " + document.getPageNumber(), new Font(Font.HELVETICA, 8, Font.NORMAL, Color.GRAY)),
                    document.right(), document.bottom() - 18, 0);
        }
    }

    // ─── Mise en forme ──────────────────────────────────────────────────────

    /** Valeur telle que le PDF l'affiche : « 1 000 000 », « 30/11/2026 », « 30/11/2026 10:00 ». */
    static String texte(Object valeur, ColonneExport.NatureColonne nature) {
        if (valeur == null) {
            return "";
        }
        return switch (nature) {
            case MONTANT -> montant(((Number) valeur).longValue());
            case TAUX -> valeur.toString().replace('.', ',') + " %";
            case DATE -> JOUR.format((LocalDate) valeur);
            case DATE_HEURE -> JOUR_HEURE.format(heureDeDouala((Instant) valeur));
            case TEXTE -> valeur.toString();
        };
    }

    private static boolean chiffre(ColonneExport.NatureColonne nature) {
        return nature == ColonneExport.NatureColonne.MONTANT || nature == ColonneExport.NatureColonne.TAUX;
    }

    /** Montant en FCFA, milliers séparés par une espace insécable : « −2 400 000 ». */
    public static String montant(long valeur) {
        String chiffres = Long.toString(Math.abs(valeur));
        StringBuilder groupe = new StringBuilder();
        for (int i = 0; i < chiffres.length(); i++) {
            if (i > 0 && (chiffres.length() - i) % 3 == 0) {
                groupe.append('\u00A0');
            }
            groupe.append(chiffres.charAt(i));
        }
        return (valeur < 0 ? "-" : "") + groupe;
    }

    private static LocalDateTime heureDeDouala(Instant instant) {
        return LocalDateTime.ofInstant(instant, BudgetaireConfiguration.FUSEAU_SODEPA);
    }

    /** Helvetica (WinAnsi) ne connaît pas les espaces fines : elles deviennent insécables. */
    public static String pdfTexte(String texte) {
        return texte == null ? "" : texte.replace('\u202F', '\u00A0').replace('\u2009', ' ');
    }
}
