package com.sodepa.erp.budgetaire.commun.export;

import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.ColumnText;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import static com.sodepa.erp.budgetaire.commun.export.ExportTableaux.pdfTexte;

/**
 * Mise en page des pièces que le budget édite : bon d'engagement, bon de
 * commande, décision de réallocation. Un titre, une fiche de valeurs, des
 * tableaux et des mentions, sur le même papier.
 *
 * <p>
 * Modèle provisoire de l'équipe, en attendant ceux de la SODEPA (H-02).
 * </p>
 */
public final class PiecePdf {

    private static final Color GRIS = new Color(0xE8, 0xEC, 0xF1);
    private static final Font TITRE = new Font(Font.HELVETICA, 15, Font.BOLD);
    private static final Font GRAS = new Font(Font.HELVETICA, 9, Font.BOLD);
    private static final Font NORMAL = new Font(Font.HELVETICA, 9, Font.NORMAL);
    private static final Font PETIT = new Font(Font.HELVETICA, 8, Font.NORMAL, Color.DARK_GRAY);

    private PiecePdf() {
    }

    /**
     * @param filigrane mot en travers de chaque page (« PROJET »), qui s'ajoute au titre ; nul pour une pièce définitive
     */
    public static byte[] produire(String titre, String filigrane, Consumer<Document> contenu) {
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 40, 40, 40, 40);
        PdfWriter ecrivain = PdfWriter.getInstance(document, sortie);
        ecrivain.setPageEvent(new ExportTableaux.NumeroDePage() {
            @Override
            public void onEndPage(PdfWriter w, Document d) {
                super.onEndPage(w, d);
                if (filigrane != null) {
                    ColumnText.showTextAligned(w.getDirectContentUnder(), Element.ALIGN_CENTER,
                            new Phrase(filigrane, new Font(Font.HELVETICA, 110, Font.BOLD, new Color(0xE3, 0xE3, 0xE3))),
                            297, 421, 45);
                }
            }
        });
        document.addTitle(pdfTexte(titre));
        document.addCreator("ERP SODEPA");
        document.open();
        document.add(new Paragraph(pdfTexte("SODEPA — Société de Développement et d'Exploitation des Productions Animales"),
                PETIT));
        Paragraph entete = new Paragraph(pdfTexte(titre
                + (filigrane == null ? "" : " (" + filigrane.toLowerCase(Locale.ROOT) + ")")), TITRE);
        entete.setSpacingBefore(10);
        entete.setSpacingAfter(10);
        document.add(entete);
        contenu.accept(document);
        document.close();
        return sortie.toByteArray();
    }

    public static PdfPTable fiche(Map<String, String> valeurs) {
        PdfPTable table = new PdfPTable(new float[]{1, 3});
        table.setWidthPercentage(100);
        valeurs.forEach((libelle, valeur) -> {
            PdfPCell cle = cellule(libelle, GRAS);
            cle.setBackgroundColor(GRIS);
            table.addCell(cle);
            table.addCell(cellule(valeur, NORMAL));
        });
        return table;
    }

    public static PdfPTable tableau(float[] largeurs, String... entetes) {
        PdfPTable table = new PdfPTable(largeurs);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String entete : entetes) {
            PdfPCell cellule = cellule(entete, GRAS);
            cellule.setBackgroundColor(GRIS);
            table.addCell(cellule);
        }
        return table;
    }

    public static void ligne(PdfPTable table, String... valeurs) {
        for (String valeur : valeurs) {
            table.addCell(cellule(valeur));
        }
    }

    public static PdfPCell cellule(String valeur) {
        return cellule(valeur, NORMAL);
    }

    private static PdfPCell cellule(String valeur, Font police) {
        PdfPCell cellule = new PdfPCell(new Phrase(pdfTexte(valeur), police));
        cellule.setPadding(4);
        return cellule;
    }

    public static Paragraph sousTitre(String texte) {
        Paragraph p = new Paragraph(pdfTexte(texte), GRAS);
        p.setSpacingBefore(12);
        p.setSpacingAfter(4);
        return p;
    }

    /** Paragraphe courant : un considérant, un article. */
    public static Paragraph paragraphe(String texte) {
        Paragraph p = new Paragraph(pdfTexte(texte), NORMAL);
        p.setSpacingAfter(5);
        return p;
    }

    /** Petite ligne grise : signature, rappel d'une règle. */
    public static Paragraph mention(String texte) {
        return new Paragraph(pdfTexte(texte), PETIT);
    }
}
