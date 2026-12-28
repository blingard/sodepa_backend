package com.sodepa.erp.budgetaire.commun.export;

import com.sodepa.erp.budgetaire.commun.export.ColonneExport.NatureColonne;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Exports Excel et PDF des tableaux du budget")
class ExportTableauxTest {

    private static final List<ColonneExport> COLONNES = List.of(
            new ColonneExport("Enregistré le", NatureColonne.DATE_HEURE, 14),
            new ColonneExport("Date", NatureColonne.DATE, 10),
            new ColonneExport("Libellé", NatureColonne.TEXTE, 20),
            new ColonneExport("Montant", NatureColonne.MONTANT, 12));

    /** 30/11/2026 à 10 h à Douala (UTC+1). */
    private static final Instant INSTANT = Instant.parse("2026-11-30T09:00:00Z");

    private final ExportTableaux export = new ExportTableaux();

    private static TableauExport tableau(List<List<Object>> lignes) {
        return new TableauExport("Historique de la ligne P01 × 6043", List.of("Exercice 2027", "Édité le 30/11/2026"),
                COLONNES, lignes);
    }

    @Test
    @DisplayName("Montant en FCFA, milliers séparés par une espace insécable, signe conservé")
    void montant() {
        assertThat(ExportTableaux.montant(0)).isEqualTo("0");
        assertThat(ExportTableaux.montant(999)).isEqualTo("999");
        assertThat(ExportTableaux.montant(2_400_000)).isEqualTo("2\u00A0400\u00A0000");
        assertThat(ExportTableaux.montant(-1_000)).isEqualTo("-1\u00A0000");
    }

    @Test
    @DisplayName("Excel : titre, contexte, en-tête, puis des nombres et des dates véritables, à l'heure de Douala")
    void excel() throws IOException {
        List<List<Object>> lignes = new ArrayList<>();
        lignes.add(List.of(INSTANT, LocalDate.of(2026, 11, 28), "Engagement", -2_300_000L));
        lignes.add(Arrays.asList(INSTANT, null, "Sans date", 10L));

        byte[] contenu = export.produire(tableau(lignes), FormatExport.XLSX);

        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(contenu))) {
            Sheet feuille = classeur.getSheetAt(0);
            assertThat(feuille.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Historique de la ligne P01 × 6043");
            assertThat(feuille.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Exercice 2027");
            Row entete = feuille.getRow(4);
            assertThat(entete.getCell(3).getStringCellValue()).isEqualTo("Montant");

            Row premiere = feuille.getRow(5);
            assertThat(DateUtil.isCellDateFormatted(premiere.getCell(0))).isTrue();
            assertThat(premiere.getCell(0).getLocalDateTimeCellValue()).isEqualTo(LocalDateTime.of(2026, 11, 30, 10, 0));
            assertThat(premiere.getCell(1).getLocalDateTimeCellValue().toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 28));
            assertThat(premiere.getCell(3).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(premiere.getCell(3).getNumericCellValue()).isEqualTo(-2_300_000d);

            assertThat(feuille.getRow(6).getCell(1)).as("valeur absente : cellule vide").isNull();
            assertThat(feuille.getPaneInformation().getHorizontalSplitPosition()).isEqualTo((short) 5);
        }
    }

    @Test
    @DisplayName("PDF : titre, montants mis en forme, numéro de page ; un tableau vide le dit")
    void pdf() throws IOException {
        byte[] plein = export.produire(tableau(List.of(List.of(INSTANT, LocalDate.of(2026, 11, 28), "Engagement",
                2_300_000L))), FormatExport.PDF);
        byte[] vide = export.produire(tableau(List.of()), FormatExport.PDF);

        try (PdfReader lecteur = new PdfReader(plein)) {
            String texte = new PdfTextExtractor(lecteur).getTextFromPage(1);
            assertThat(texte).contains("Historique de la ligne P01").contains("Engagement")
                    .contains("30/11/2026 10:00").contains("Page 1");
            // L'extracteur rend l'espace ins\u00E9cable par plusieurs blancs.
            assertThat(texte.replaceAll("[\\s\u00A0]+", " ")).contains("2 300 000");
        }
        try (PdfReader lecteur = new PdfReader(vide)) {
            assertThat(new PdfTextExtractor(lecteur).getTextFromPage(1)).contains("Aucune ligne.");
        }
    }

    @Test
    @DisplayName("Page de garde sans tableau : titre et contexte seuls, en PDF comme en Excel (#282)")
    void pageDeGarde() throws IOException {
        List<TableauExport> avecGarde = List.of(new TableauExport("Projet de performance annuel 2028",
                List.of("1 programme(s) validé(s)"), List.of(), List.of()), tableau(List.of()));

        try (PdfReader lecteur = new PdfReader(export.produire(avecGarde, FormatExport.PDF))) {
            String texte = new PdfTextExtractor(lecteur).getTextFromPage(1);
            assertThat(texte).contains("Projet de performance annuel 2028").contains("1 programme(s)")
                    .contains("Historique de la ligne P01").containsOnlyOnce("Aucune ligne.");
        }
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(
                export.produire(avecGarde, FormatExport.XLSX)))) {
            assertThat(classeur.getNumberOfSheets()).isEqualTo(2);
        }
    }
}
