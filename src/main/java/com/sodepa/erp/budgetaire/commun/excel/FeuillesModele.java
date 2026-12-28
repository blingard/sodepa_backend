package com.sodepa.erp.budgetaire.commun.excel;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.util.List;

/** Mise en forme des modèles d'import que l'ERP fournit : en-têtes, colonnes de code en texte, listes. */
public final class FeuillesModele {

    /** Lignes préparées (format texte, listes) au-delà des lignes existantes. */
    public static final int LIGNES_PREPAREES = 2_000;

    private FeuillesModele() {
    }

    public static CellStyle styleEntete(XSSFWorkbook classeur) {
        CellStyle style = classeur.createCellStyle();
        Font gras = classeur.createFont();
        gras.setBold(true);
        style.setFont(gras);
        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return style;
    }

    public static void entetes(Sheet onglet, List<String> titres, CellStyle style, int[] largeurs) {
        Row row = onglet.createRow(0);
        for (int i = 0; i < titres.size(); i++) {
            row.createCell(i).setCellValue(titres.get(i));
            row.getCell(i).setCellStyle(style);
            onglet.setColumnWidth(i, largeurs[i] * 256);
        }
        onglet.createFreezePane(0, 1);
    }

    /** Format texte sur les colonnes de code, cellules existantes et lignes préparées. */
    public static void formatTexte(Sheet onglet, int[] colonnes, CellStyle texte) {
        for (int colonne : colonnes) {
            onglet.setDefaultColumnStyle(colonne, texte);
        }
        for (int r = 1; r <= onglet.getLastRowNum(); r++) {
            Row row = onglet.getRow(r);
            for (int colonne : colonnes) {
                if (row != null && row.getCell(colonne) != null) {
                    row.getCell(colonne).setCellStyle(texte);
                }
            }
        }
    }

    public static void listeDeroulante(Sheet onglet, int colonne, String[] valeurs) {
        DataValidationHelper aide = onglet.getDataValidationHelper();
        DataValidationConstraint liste = aide.createExplicitListConstraint(valeurs);
        DataValidation validation = aide.createValidation(liste,
                new CellRangeAddressList(1, LIGNES_PREPAREES, colonne, colonne));
        validation.setShowErrorBox(true);
        onglet.addValidationData(validation);
    }

    /** Liste déroulante des valeurs de la première colonne d'un autre onglet : les codes d'un référentiel. */
    public static void listeDepuisOnglet(Sheet onglet, int colonne, String source, int nombre) {
        if (nombre == 0) {
            return;
        }
        DataValidationHelper aide = onglet.getDataValidationHelper();
        DataValidation validation = aide.createValidation(
                aide.createFormulaListConstraint("'" + source + "'!$A$2:$A$" + (nombre + 1)),
                new CellRangeAddressList(1, LIGNES_PREPAREES, colonne, colonne));
        validation.setShowErrorBox(true);
        onglet.addValidationData(validation);
    }
}
