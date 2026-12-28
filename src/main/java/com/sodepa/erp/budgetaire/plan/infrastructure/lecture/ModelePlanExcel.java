package com.sodepa.erp.budgetaire.plan.infrastructure.lecture;

import com.sodepa.erp.budgetaire.commun.excel.FeuillesModele;
import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique;
import com.sodepa.erp.budgetaire.plan.application.controle.ControlesPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.List;

/**
 * Modèle d'import du plan de codification, prérempli avec le plan en vigueur
 * (US-BUD-106, étape 1 du parcours).
 *
 * <p>
 * Le plan est permanent : on ne repart jamais d'une feuille vide, on corrige
 * celui qui est en vigueur puis on le réimporte. Le classeur a la forme que
 * {@link LecteurPlanExcel} relit : mêmes onglets, mêmes en-têtes. Les colonnes
 * de code sont au format texte, pour qu'un code tapé {@code 01} ne devienne
 * pas le nombre 1.
 * </p>
 */
@Component
public class ModelePlanExcel {

    private static final String[] LISEZ_MOI = {
            "Plan de codification budgétaire — modèle d'import",
            "",
            "Ce classeur contient le plan en vigueur. Corrigez-le, puis importez-le depuis l'écran "
                    + "Budget > Plan de codification.",
            "Le fichier décrit le plan COMPLET : un élément absent du fichier sera retiré à la date d'effet "
                    + "(jamais supprimé).",
            "",
            "Onglet Plan : une ligne par élément, dans n'importe quel ordre.",
            "  Niveau : PROGRAMME, ACTION, ACTIVITE ou TACHE.",
            "  Code : 30 caractères au plus, lettres sans accent, chiffres, « - », « . » ou « _ ». "
                    + "Un code ne change jamais de sens.",
            "  Code parent : vide pour un programme ; sinon le code de l'élément du niveau juste au-dessus.",
            "  Libellé : obligatoire, 255 caractères au plus. Description : facultative, 1 000 caractères au plus.",
            "  Responsable : identifiant de connexion d'un utilisateur actif ; obligatoire pour un programme.",
            "  Un élément existant ne change ni de niveau ni de parent : pour le déplacer, retirez son code "
                    + "et créez-en un nouveau.",
            "",
            "Onglet Indicateurs : une ligne par indicateur, dix au plus par élément.",
            "  Cible : nombre positif ou nul, quatre décimales au plus.",
            "  Un élément sans ligne ici n'aura plus d'indicateur.",
            "",
            "La référence de signature, les dates et le PDF signé se saisissent dans l'écran d'import.",
    };

    /**
     * @param plan éléments actifs du plan en vigueur, dans l'ordre de l'arbre
     * @return le classeur, en octets
     */
    public byte[] produire(List<ElementPlan> plan) {
        try (XSSFWorkbook classeur = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            CellStyle entete = FeuillesModele.styleEntete(classeur);
            CellStyle texte = classeur.createCellStyle();
            texte.setDataFormat(classeur.createDataFormat().getFormat("@"));

            Sheet lisezMoi = classeur.createSheet("Lisez-moi");
            for (int i = 0; i < LISEZ_MOI.length; i++) {
                lisezMoi.createRow(i).createCell(0).setCellValue(LISEZ_MOI[i]);
            }
            lisezMoi.setColumnWidth(0, 120 * 256);

            Sheet onglet = classeur.createSheet(ControlesPlan.ONGLET_PLAN);
            FeuillesModele.entetes(onglet, LecteurPlanExcel.COLONNES_PLAN, entete, new int[]{14, 24, 24, 50, 60, 22});
            int numero = 1;
            for (ElementPlan e : plan) {
                Row row = onglet.createRow(numero++);
                row.createCell(0).setCellValue(e.niveau().name());
                row.createCell(1).setCellValue(e.code());
                row.createCell(2).setCellValue(e.codeParent() == null ? "" : e.codeParent());
                row.createCell(3).setCellValue(e.libelle());
                row.createCell(4).setCellValue(e.description() == null ? "" : e.description());
                row.createCell(5).setCellValue(e.responsableLogin() == null ? "" : e.responsableLogin());
            }
            FeuillesModele.formatTexte(onglet, new int[]{1, 2, 5}, texte);
            FeuillesModele.listeDeroulante(onglet, 0, Arrays.stream(NiveauProgrammatique.values()).map(Enum::name)
                    .toArray(String[]::new));

            Sheet indicateurs = classeur.createSheet(ControlesPlan.ONGLET_INDICATEURS);
            FeuillesModele.entetes(indicateurs, LecteurPlanExcel.COLONNES_INDICATEURS, entete, new int[]{24, 50, 14, 14});
            numero = 1;
            for (ElementPlan e : plan) {
                for (IndicateurCible i : e.indicateurs()) {
                    Row row = indicateurs.createRow(numero++);
                    row.createCell(0).setCellValue(e.code());
                    row.createCell(1).setCellValue(i.libelle());
                    row.createCell(2).setCellValue(i.unite());
                    row.createCell(3).setCellValue(i.cible().doubleValue());
                }
            }
            FeuillesModele.formatTexte(indicateurs, new int[]{0}, texte);

            classeur.setActiveSheet(1);
            classeur.write(sortie);
            return sortie.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("Le modèle du plan de codification n'a pas pu être produit.", e);
        }
    }
}
