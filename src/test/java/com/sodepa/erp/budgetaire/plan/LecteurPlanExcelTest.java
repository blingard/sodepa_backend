package com.sodepa.erp.budgetaire.plan;

import com.sodepa.erp.budgetaire.nomenclature.application.IndicateurCible;
import com.sodepa.erp.budgetaire.plan.application.controle.ElementPlan;
import com.sodepa.erp.budgetaire.plan.application.controle.ErreurPlan;
import com.sodepa.erp.budgetaire.plan.application.lecture.ContenuPlanBrut;
import com.sodepa.erp.budgetaire.plan.application.lecture.LigneIndicateurBrute;
import com.sodepa.erp.budgetaire.plan.application.lecture.LignePlanBrute;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.LecteurPlanExcel;
import com.sodepa.erp.budgetaire.plan.infrastructure.lecture.ModelePlanExcel;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.ACTION;
import static com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.NiveauProgrammatique.PROGRAMME;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Lecture d'un classeur de plan de codification (US-BUD-106, conception § 5).
 *
 * <p>
 * Les classeurs sont construits ici avec POI : le lecteur doit retrouver ses
 * colonnes par leur en-tête, quels que soient l'ordre, la casse et les
 * accents, et lire les cellules comme l'utilisateur les voit.
 * </p>
 */
class LecteurPlanExcelTest {

    private final LecteurPlanExcel lecteur = new LecteurPlanExcel();

    private interface Remplissage {
        void remplir(XSSFWorkbook classeur);
    }

    private static byte[] classeur(Remplissage remplissage) throws IOException {
        try (XSSFWorkbook classeur = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            remplissage.remplir(classeur);
            classeur.write(sortie);
            return sortie.toByteArray();
        }
    }

    private static void ligne(Sheet onglet, int numero, Object... valeurs) {
        Row row = onglet.createRow(numero);
        for (int i = 0; i < valeurs.length; i++) {
            Object v = valeurs[i];
            if (v instanceof Number n) {
                row.createCell(i).setCellValue(n.doubleValue());
            } else if (v != null) {
                row.createCell(i).setCellValue(v.toString());
            }
        }
    }

    private static List<String> codes(ContenuPlanBrut contenu) {
        return contenu.erreurs().stream().map(ErreurPlan::code).toList();
    }

    @Test
    @DisplayName("le modèle produit par l'ERP se relit à l'identique")
    void modeleRelu() {
        List<ElementPlan> plan = List.of(
                new ElementPlan("P01", PROGRAMME, null, "Production animale", "Élevage bovin", UUID.randomUUID(),
                        "a.diallo", List.of(), true, null),
                new ElementPlan("P01-A01", ACTION, "P01", "Santé animale", null, null, null,
                        List.of(new IndicateurCible("Taux de couverture", "%", new BigDecimal("95.5"))), true, null));

        ContenuPlanBrut contenu = lecteur.lire(new ModelePlanExcel().produire(plan));

        assertEquals(List.of(), contenu.erreurs());
        assertEquals(List.of(
                new LignePlanBrute(2, "PROGRAMME", "P01", null, "Production animale", "Élevage bovin", "a.diallo"),
                new LignePlanBrute(3, "ACTION", "P01-A01", "P01", "Santé animale", null, null)), contenu.plan());
        assertEquals(List.of(new LigneIndicateurBrute(2, "P01-A01", "Taux de couverture", "%", "95.5")),
                contenu.indicateurs());
    }

    @Test
    @DisplayName("colonnes repérées par leur en-tête, dans n'importe quel ordre, sans souci d'accents ni de casse")
    void colonnesParEntete() throws IOException {
        byte[] fichier = classeur(c -> {
            Sheet plan = c.createSheet("plan");
            ligne(plan, 0, "RESPONSABLE", "code", "Libelle", "niveau", "code PARENT", "Description", "Remarque");
            ligne(plan, 1, " a.diallo ", "P01", "Production animale", "Programme", null, null, "ignorée");
            ligne(plan, 2);
            ligne(plan, 4, null, "P01-A01", "Santé animale", "Action", "P01");
            Sheet indicateurs = c.createSheet("INDICATEURS");
            ligne(indicateurs, 0, "Cible", "Unite", "Libellé", "Code element");
            ligne(indicateurs, 1, 12000, "têtes", "Têtes vaccinées", "P01-A01");
        });

        ContenuPlanBrut contenu = lecteur.lire(fichier);

        assertEquals(List.of(), contenu.erreurs());
        assertEquals(List.of(
                new LignePlanBrute(2, "Programme", "P01", null, "Production animale", null, "a.diallo"),
                new LignePlanBrute(5, "Action", "P01-A01", "P01", "Santé animale", null, null)), contenu.plan());
        assertEquals(List.of(new LigneIndicateurBrute(2, "P01-A01", "Têtes vaccinées", "têtes", "12000")),
                contenu.indicateurs());
    }

    @Test
    @DisplayName("un code saisi comme nombre se lit sans décimale, un format personnalisé tel qu'affiché")
    void codesNumeriques() throws IOException {
        byte[] fichier = classeur(c -> {
            Sheet plan = c.createSheet("Plan");
            ligne(plan, 0, "Niveau", "Code", "Code parent", "Libellé", "Description", "Responsable");
            ligne(plan, 1, "Programme", 12, null, "Douze", null, "a.diallo");
            ligne(plan, 2, "Programme", 7, null, "Sept", null, "a.diallo");
            CellStyle deuxChiffres = c.createCellStyle();
            deuxChiffres.setDataFormat(c.createDataFormat().getFormat("00"));
            plan.getRow(2).getCell(1).setCellStyle(deuxChiffres);
            Sheet indicateurs = c.createSheet("Indicateurs");
            ligne(indicateurs, 0, "Code élément", "Libellé", "Unité", "Cible");
            ligne(indicateurs, 1, "12", "Taux", "%", 0.955);
            CellStyle pourcentage = c.createCellStyle();
            pourcentage.setDataFormat(c.createDataFormat().getFormat("0%"));
            indicateurs.getRow(1).getCell(3).setCellStyle(pourcentage);
        });

        ContenuPlanBrut contenu = lecteur.lire(fichier);

        assertEquals(List.of("12", "07"), contenu.plan().stream().map(LignePlanBrute::code).toList());
        assertEquals("0.955", contenu.indicateurs().get(0).cible(), "la cible se lit en valeur, pas en affichage");
    }

    @Test
    @DisplayName("onglets ou colonnes absents : toutes les erreurs de structure d'un coup")
    void structureIncomplete() throws IOException {
        byte[] fichier = classeur(c -> {
            Sheet plan = c.createSheet("Plan");
            ligne(plan, 0, "Niveau", "Code", "Libellé");
        });

        ContenuPlanBrut contenu = lecteur.lire(fichier);

        assertEquals(List.of("ONGLET_ABSENT", "COLONNE_ABSENTE", "COLONNE_ABSENTE", "COLONNE_ABSENTE"),
                codes(contenu));
        assertEquals(List.of("Code parent", "Description", "Responsable"),
                contenu.erreurs().stream().skip(1).map(ErreurPlan::colonne).toList());
        assertEquals(List.of(), contenu.plan());
    }

    @Test
    @DisplayName("un fichier qui n'est pas un xlsx est illisible, sans détail technique")
    void fichierIllisible() {
        ContenuPlanBrut contenu = lecteur.lire("Niveau;Code\nProgramme;P01".getBytes(StandardCharsets.UTF_8));

        assertEquals(List.of("FICHIER_ILLISIBLE"), codes(contenu));
        assertTrue(contenu.erreurs().get(0).message().contains(".xlsx"));
    }

    @Test
    @DisplayName("au-delà de 5 000 éléments, ce n'est pas un plan de codification")
    void fichierTropGrand() throws IOException {
        byte[] fichier = classeur(c -> {
            Sheet plan = c.createSheet("Plan");
            ligne(plan, 0, "Niveau", "Code", "Code parent", "Libellé", "Description", "Responsable");
            for (int i = 1; i <= 5_001; i++) {
                ligne(plan, i, "Programme", "P" + i, null, "Programme " + i, null, "a.diallo");
            }
            ligne(c.createSheet("Indicateurs"), 0, "Code élément", "Libellé", "Unité", "Cible");
        });

        assertEquals(List.of("FICHIER_TROP_GRAND"), codes(lecteur.lire(fichier)));
    }
}
