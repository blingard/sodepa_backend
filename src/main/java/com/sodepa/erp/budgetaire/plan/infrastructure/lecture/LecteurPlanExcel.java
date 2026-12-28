package com.sodepa.erp.budgetaire.plan.infrastructure.lecture;

import com.sodepa.erp.budgetaire.plan.application.controle.ControlesPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.application.lecture.ContenuPlanBrut;
import com.sodepa.erp.budgetaire.plan.application.lecture.LecteurPlan;
import com.sodepa.erp.budgetaire.plan.application.lecture.LigneIndicateurBrute;
import com.sodepa.erp.budgetaire.plan.application.lecture.LignePlanBrute;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lecteur du classeur Excel au modèle de l'ERP (US-BUD-106) : onglets
 * « Plan » et « Indicateurs », en-têtes en première ligne.
 *
 * <p>
 * Les colonnes sont repérées par leur en-tête, sans tenir compte de la casse
 * ni des accents : l'ordre des colonnes est libre. Les cellules sont rendues en
 * texte, sans évaluer aucune formule (seule la valeur en cache est lue), et un
 * code saisi en nombre au format {@code 00} garde son zéro de tête.
 * </p>
 *
 * <p>
 * Un classeur à macros, protégé par mot de passe ou qui n'est pas un xlsx est
 * refusé ; POI protège lui-même contre les archives zip piégées.
 * </p>
 */
@Component
@Slf4j
public class LecteurPlanExcel implements LecteurPlan {

    /** Au-delà, ce n'est pas un plan de codification : quelques centaines d'éléments au plus. */
    static final int LIGNES_PLAN_MAX = 5_000;
    static final int LIGNES_INDICATEURS_MAX = 10_000;

    static final List<String> COLONNES_PLAN =
            List.of("Niveau", "Code", "Code parent", "Libellé", "Description", "Responsable");
    static final List<String> COLONNES_INDICATEURS = List.of("Code élément", "Libellé", "Unité", "Cible");

    private static final DataFormatter FORMAT = new DataFormatter(Locale.ROOT);

    @Override
    public ContenuPlanBrut lire(byte[] contenu) {
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(contenu))) {
            if (classeur.isMacroEnabled()) {
                return ContenuPlanBrut.illisible(List.of(ErreurPlan.fichier("FICHIER_ILLISIBLE",
                        "Le classeur contient des macros : enregistrez-le au format .xlsx, sans macro.")));
            }
            List<ErreurPlan> erreurs = new ArrayList<>();
            Sheet plan = onglet(classeur, ControlesPlan.ONGLET_PLAN, erreurs);
            Sheet indicateurs = onglet(classeur, ControlesPlan.ONGLET_INDICATEURS, erreurs);
            Map<String, Integer> colonnesPlan = plan == null ? null
                    : colonnes(plan, ControlesPlan.ONGLET_PLAN, COLONNES_PLAN, erreurs);
            Map<String, Integer> colonnesIndicateurs = indicateurs == null ? null
                    : colonnes(indicateurs, ControlesPlan.ONGLET_INDICATEURS, COLONNES_INDICATEURS, erreurs);
            if (!erreurs.isEmpty()) {
                return ContenuPlanBrut.illisible(erreurs);
            }

            List<LignePlanBrute> lignesPlan = new ArrayList<>();
            for (Row row : plan) {
                if (row.getRowNum() == 0 || vide(row, colonnesPlan)) {
                    continue;
                }
                lignesPlan.add(new LignePlanBrute(row.getRowNum() + 1,
                        texte(row, colonnesPlan, "Niveau"),
                        texte(row, colonnesPlan, "Code"),
                        texte(row, colonnesPlan, "Code parent"),
                        texte(row, colonnesPlan, "Libellé"),
                        texte(row, colonnesPlan, "Description"),
                        texte(row, colonnesPlan, "Responsable")));
            }
            List<LigneIndicateurBrute> lignesIndicateurs = new ArrayList<>();
            for (Row row : indicateurs) {
                if (row.getRowNum() == 0 || vide(row, colonnesIndicateurs)) {
                    continue;
                }
                lignesIndicateurs.add(new LigneIndicateurBrute(row.getRowNum() + 1,
                        texte(row, colonnesIndicateurs, "Code élément"),
                        texte(row, colonnesIndicateurs, "Libellé"),
                        texte(row, colonnesIndicateurs, "Unité"),
                        nombre(row.getCell(colonnesIndicateurs.get(cle("Cible"))))));
            }
            if (lignesPlan.size() > LIGNES_PLAN_MAX || lignesIndicateurs.size() > LIGNES_INDICATEURS_MAX) {
                return ContenuPlanBrut.illisible(List.of(ErreurPlan.fichier("FICHIER_TROP_GRAND",
                        "Le classeur dépasse " + LIGNES_PLAN_MAX + " éléments ou " + LIGNES_INDICATEURS_MAX
                                + " indicateurs : ce n'est pas un plan de codification.")));
            }
            return new ContenuPlanBrut(lignesPlan, lignesIndicateurs, List.of());
        } catch (Exception e) {
            // Fichier tronqué, chiffré, OLE2, archive piégée… : aucun détail technique pour l'utilisateur.
            log.info("Classeur de plan de codification illisible : {}", e.toString());
            return ContenuPlanBrut.illisible(List.of(ErreurPlan.fichier("FICHIER_ILLISIBLE",
                    "Le fichier n'est pas un classeur Excel (.xlsx) lisible. Repartez du modèle téléchargé "
                            + "depuis l'ERP, sans mot de passe ni macro.")));
        }
    }

    private static Sheet onglet(XSSFWorkbook classeur, String nom, List<ErreurPlan> erreurs) {
        for (int i = 0; i < classeur.getNumberOfSheets(); i++) {
            if (cle(classeur.getSheetName(i)).equals(cle(nom))) {
                return classeur.getSheetAt(i);
            }
        }
        erreurs.add(new ErreurPlan(nom, null, null, "ONGLET_ABSENT",
                "Le classeur n'a pas d'onglet « " + nom + " » : repartez du modèle téléchargé depuis l'ERP."));
        return null;
    }

    /** Position de chaque colonne attendue, repérée par son en-tête en première ligne. */
    private static Map<String, Integer> colonnes(Sheet onglet, String nom, List<String> attendues,
                                                 List<ErreurPlan> erreurs) {
        Map<String, Integer> lues = new HashMap<>();
        Row entete = onglet.getRow(0);
        if (entete != null) {
            for (Cell cellule : entete) {
                String titre = texte(cellule);
                if (titre != null) {
                    lues.putIfAbsent(cle(titre), cellule.getColumnIndex());
                }
            }
        }
        Map<String, Integer> positions = new LinkedHashMap<>();
        for (String colonne : attendues) {
            Integer position = lues.get(cle(colonne));
            if (position == null) {
                erreurs.add(new ErreurPlan(nom, 1, colonne, "COLONNE_ABSENTE",
                        "L'onglet « " + nom + " » n'a pas de colonne « " + colonne + " » en première ligne."));
            } else {
                positions.put(cle(colonne), position);
            }
        }
        return positions;
    }

    private static boolean vide(Row row, Map<String, Integer> colonnes) {
        return colonnes.values().stream().allMatch(i -> texte(row.getCell(i)) == null);
    }

    private static String texte(Row row, Map<String, Integer> colonnes, String colonne) {
        return texte(row.getCell(colonnes.get(cle(colonne))));
    }

    /**
     * Texte d'une cellule, sans espaces autour ; {@code null} si elle est vide.
     * Un nombre au format « Standard » s'écrit sans décimale inutile (12, pas
     * 12.0) ; un nombre au format personnalisé ({@code 00}) tel qu'affiché.
     */
    static String texte(Cell cellule) {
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
    private static String nombre(Cell cellule) {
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
    static String cle(String texte) {
        return Normalizer.normalize(texte.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
