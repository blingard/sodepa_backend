package com.sodepa.erp.budgetaire.commun.excel;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.Locale;

/** Lecture des cellules d'un classeur importé, partagée par les imports du budget. Aucune formule n'est évaluée. */
public final class CellulesExcel {

    private static final DataFormatter FORMAT = new DataFormatter(Locale.ROOT);

    private CellulesExcel() {
    }

    /**
     * Texte d'une cellule, sans espaces autour ; {@code null} si elle est vide.
     * Un nombre au format « Standard » s'écrit sans décimale inutile (12, pas
     * 12.0) ; un nombre au format personnalisé ({@code 00}) tel qu'affiché.
     */
    public static String texte(Cell cellule) {
        if (cellule == null) {
            return null;
        }
        boolean formule = cellule.getCellType() == CellType.FORMULA;
        CellType type = formule ? cellule.getCachedFormulaResultType() : cellule.getCellType();
        String valeur = switch (type) {
            case STRING -> cellule.getStringCellValue();
            case BOOLEAN -> String.valueOf(cellule.getBooleanCellValue());
            case NUMERIC -> {
                if (DateUtil.isCellDateFormatted(cellule)) {
                    yield cellule.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                boolean formatStandard = "General".equalsIgnoreCase(cellule.getCellStyle().getDataFormatString());
                yield formule || formatStandard ? simple(cellule.getNumericCellValue()) : FORMAT.formatCellValue(cellule);
            }
            default -> null;
        };
        if (valeur == null) {
            return null;
        }
        String nettoye = valeur.replace(' ', ' ').strip();
        return nettoye.isEmpty() ? null : nettoye;
    }

    /** Une cible se lit en valeur, quel que soit son format d'affichage (95 % reste 95 si saisi 95). */
    public static String nombre(Cell cellule) {
        if (cellule != null) {
            CellType type = cellule.getCellType() == CellType.FORMULA
                    ? cellule.getCachedFormulaResultType() : cellule.getCellType();
            if (type == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cellule)) {
                return simple(cellule.getNumericCellValue());
            }
        }
        return texte(cellule);
    }

    private static String simple(double valeur) {
        BigDecimal v = BigDecimal.valueOf(valeur).stripTrailingZeros();
        return (v.scale() < 0 ? v.setScale(0) : v).toPlainString();
    }

    /** Clé de comparaison d'un en-tête ou d'un nom d'onglet : sans accents, casse ni espaces autour. */
    public static String cle(String texte) {
        return Normalizer.normalize(texte.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
