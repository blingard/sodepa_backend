package com.sodepa.erp.budgetaire.importation.infrastructure.lecture;

import com.sodepa.erp.budgetaire.commun.excel.CellulesExcel;
import com.sodepa.erp.budgetaire.importation.application.controle.ErreurBudget;
import com.sodepa.erp.budgetaire.importation.application.controle.LigneBudgetBrute;
import com.sodepa.erp.budgetaire.importation.application.lecture.LecteurBudget;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Lecteur du modèle Excel de l'ERP (US-BUD-111) : onglet « Budget », en-têtes
 * en première ligne, colonnes repérées par leur nom dans n'importe quel ordre.
 * Les autres onglets (référentiels, synthèse) aident à la saisie et ne sont pas lus.
 */
@Component
@Slf4j
public class LecteurBudgetExcel implements LecteurBudget {

    static final String ONGLET = "Budget";
    /** Au-delà, ce n'est pas un budget de la SODEPA : quelques centaines de lignes. */
    static final int LIGNES_MAX = 5_000;

    static final List<String> COLONNES =
            List.of("Code structure", "Code élément", "Code nature", "Code source", "Crédit (FCFA)", "Commentaire");

    @Override
    public Contenu lire(byte[] fichier) {
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(fichier))) {
            if (classeur.isMacroEnabled()) {
                return refus("FICHIER_ILLISIBLE",
                        "Le classeur contient des macros : enregistrez-le au format .xlsx, sans macro.");
            }
            Sheet onglet = null;
            for (Sheet s : classeur) {
                if (CellulesExcel.cle(s.getSheetName()).equals(CellulesExcel.cle(ONGLET))) {
                    onglet = s;
                }
            }
            if (onglet == null) {
                return refus("ONGLET_ABSENT",
                        "Le classeur n'a pas d'onglet « " + ONGLET + " » : repartez du modèle téléchargé depuis l'ERP.");
            }
            return lignes(onglet);
        } catch (Exception e) {
            // Fichier tronqué, chiffré, archive piégée… : aucun détail technique pour l'utilisateur.
            log.info("Classeur de budget illisible : {}", e.toString());
            return refus("FICHIER_ILLISIBLE", "Le fichier n'est pas un classeur Excel (.xlsx) lisible. Repartez du modèle "
                    + "téléchargé depuis l'ERP, sans mot de passe ni macro.");
        }
    }

    private static Contenu lignes(Sheet onglet) {
        Map<String, Integer> positions = new HashMap<>();
        if (onglet.getRow(0) != null) {
            for (Cell cellule : onglet.getRow(0)) {
                String titre = CellulesExcel.texte(cellule);
                if (titre != null) {
                    positions.putIfAbsent(CellulesExcel.cle(titre), cellule.getColumnIndex());
                }
            }
        }
        List<ErreurBudget> erreurs = COLONNES.stream().filter(c -> !positions.containsKey(CellulesExcel.cle(c)))
                .map(c -> new ErreurBudget(1, c, "COLONNE_ABSENTE",
                        "L'onglet « " + ONGLET + " » n'a pas de colonne « " + c + " » en première ligne."))
                .toList();
        if (!erreurs.isEmpty()) {
            return new Contenu(List.of(), erreurs);
        }
        List<LigneBudgetBrute> lignes = new ArrayList<>();
        for (Row row : onglet) {
            if (row.getRowNum() == 0) {
                continue;
            }
            String[] v = new String[COLONNES.size()];
            for (int c = 0; c < v.length; c++) {
                Cell cellule = row.getCell(positions.get(CellulesExcel.cle(COLONNES.get(c))));
                v[c] = c == 4 ? CellulesExcel.nombre(cellule) : CellulesExcel.texte(cellule);
            }
            // Une ligne vide se saute ; la section calculée du modèle ne suffit pas à la remplir.
            if (Arrays.stream(v).anyMatch(Objects::nonNull)) {
                lignes.add(new LigneBudgetBrute(row.getRowNum() + 1, v[0], v[1], v[2], v[3], v[4], v[5]));
            }
        }
        if (lignes.size() > LIGNES_MAX) {
            return refus("FICHIER_TROP_GRAND", "Le classeur dépasse " + LIGNES_MAX + " lignes : ce n'est pas un budget.");
        }
        return lignes.isEmpty() ? refus("FICHIER_VIDE", "L'onglet « " + ONGLET + " » ne contient aucune ligne.")
                : new Contenu(lignes, List.of());
    }

    private static Contenu refus(String code, String message) {
        return new Contenu(List.of(), List.of(ErreurBudget.fichier(code, message)));
    }
}
