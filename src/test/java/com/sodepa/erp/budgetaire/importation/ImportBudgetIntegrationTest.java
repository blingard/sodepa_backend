package com.sodepa.erp.budgetaire.importation;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.commun.OperationReferentiel;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.importation.application.controle.ErreurBudget;
import com.sodepa.erp.budgetaire.importation.application.inputs.ImporterBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.LignesVersionBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.inputs.ListerVersionsBudgetInput;
import com.sodepa.erp.budgetaire.importation.application.outputs.RapportBudgetOutput;
import com.sodepa.erp.budgetaire.importation.infrastructure.adapter.ImportBudgetAdapter;
import com.sodepa.erp.budgetaire.importation.infrastructure.entities.EtatVersionBudget;
import com.sodepa.erp.budgetaire.ligne.application.outputs.TotalSectionOutput;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-111 : aperçu, blocage à la première erreur, soumission, validation et relecture d'un budget importé. */
class ImportBudgetIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private TestEntityManager em;
    @Autowired private ImportBudgetAdapter imports;
    @Autowired private LigneBudgetaireRepository lignes;

    private JeuBudgetaire jeu;

    @BeforeEach
    void exercice() {
        jeu = JeuBudgetaire.enBase(em);
        jeu.ajouterStructure("IT_YAOUNDE", "Abattoir de Yaoundé");
    }

    private static final Object[] VACCINS = {"IT_NDOKAYO", "IT-P01-A01-01-T01", "IT-6043", "IT-RP", 10_000_000, "Vaccins"};
    private static final Object[] SUIVI = {"IT_YAOUNDE", "IT-P01-A01-02", "IT-6043", "IT-RP", 3_000_000, null};
    private static final Object[] VENTES = {"IT_NDOKAYO", "IT-P01-A01-02", "IT-7011", null, "45 000 000", null};

    /** Classeur à l'image du modèle ; la première ligne de données est la ligne 2. */
    private static MockMultipartFile classeur(Object[]... rangees) {
        try (XSSFWorkbook classeur = new XSSFWorkbook(); ByteArrayOutputStream sortie = new ByteArrayOutputStream()) {
            Sheet onglet = classeur.createSheet("Budget");
            Object[][] toutes = new Object[rangees.length + 1][];
            toutes[0] = new Object[]{"Code structure", "Code élément", "Code nature", "Code source", "Crédit (FCFA)", "Commentaire"};
            System.arraycopy(rangees, 0, toutes, 1, rangees.length);
            for (int r = 0; r < toutes.length; r++) {
                Row row = onglet.createRow(r);
                for (int c = 0; c < toutes[r].length; c++) {
                    if (toutes[r][c] instanceof Number n) {
                        row.createCell(c).setCellValue(n.doubleValue());
                    } else if (toutes[r][c] != null) {
                        row.createCell(c).setCellValue(toutes[r][c].toString());
                    }
                }
            }
            classeur.write(sortie);
            return new MockMultipartFile("fichier", "budget-2027.xlsx", null, sortie.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private ImporterBudgetInput demande(MockMultipartFile fichier) {
        return new ImporterBudgetInput(jeu.exercice2027, fichier, "Budget voté");
    }

    private List<String> messages(Object[]... rangees) {
        RapportBudgetOutput rapport = imports.analyser(demande(classeur(rangees)));
        assertThat(rapport.valide()).isFalse();
        return rapport.erreurs().stream().map(ErreurBudget::message).toList();
    }

    @Test
    @DisplayName("Import valide : aperçu par section, puis lignes créées par la validation d'un second utilisateur")
    void importValide() {
        MockMultipartFile fichier = classeur(VACCINS, SUIVI, VENTES);

        RapportBudgetOutput apercu = imports.analyser(demande(fichier));
        assertThat(apercu.valide()).isTrue();
        assertThat(apercu.nbLignes()).isEqualTo(3);
        assertThat(apercu.totalCharges()).isEqualTo(13_000_000L);
        assertThat(apercu.totalProduits()).isEqualTo(45_000_000L);
        assertThat(apercu.totaux()).extracting(TotalSectionOutput::nombre).containsExactly(2L, 1L);

        SubmissionOutput demande = imports.initImporter(demande(fichier));
        assertThat(lignes.findByExerciceId(jeu.exercice2027)).as("rien avant la validation").isEmpty();
        assertThatThrownBy(() -> imports.initImporter(demande(fichier))).isInstanceOf(ConflitMetierException.class)
                .hasMessageContaining("attend déjà");
        assertThatThrownBy(() -> imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null)))
                .as("quatre yeux").isInstanceOf(ConflitMetierException.class);

        connecte(VALIDATEUR);
        assertThat(imports.demandesEnAttente(PageRequest.of(0, 10)).content()).singleElement()
                .satisfies(d -> {
                    assertThat(d.operation()).isEqualTo(OperationReferentiel.IMPORTER);
                    assertThat(d.proposition().totalCharges()).isEqualTo(13_000_000L);
                });
        imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null));

        assertThat(lignes.findByExerciceId(jeu.exercice2027)).hasSize(3)
                .allSatisfy(l -> assertThat(l.getVersionImportId()).isEqualTo(demande.entityId()));
        assertThat(imports.lister(new ListerVersionsBudgetInput(jeu.exercice2027, PageRequest.of(0, 10))).content())
                .singleElement().satisfies(v -> {
                    assertThat(v.etat()).isEqualTo(EtatVersionBudget.VALIDEE);
                    assertThat(v.numero()).isEqualTo(1);
                });
        assertThat(imports.lignesDeVersion(new LignesVersionBudgetInput(demande.entityId(), PageRequest.of(0, 2))).content())
                .extracting("ligneFichier").containsExactly(2, 3);
    }

    @Test
    @DisplayName("Un code inconnu bloque tout : « Ligne 3 : tâche P09-A01-01-T07 inconnue », rien n'est créé ni soumis")
    void codeInconnu() {
        Object[] inconnue = {"IT_NDOKAYO", "P09-A01-01-T07", "IT-6043", "IT-RP", 1, null};
        assertThat(messages(VACCINS, inconnue)).containsExactly("Ligne 3 : tâche P09-A01-01-T07 inconnue");
        assertThatThrownBy(() -> imports.initImporter(demande(classeur(VACCINS, inconnue))))
                .isInstanceOf(RequeteInvalideException.class).hasMessageContaining("aucune ligne n'a été créée");
        assertThat(lignes.findByExerciceId(jeu.exercice2027)).isEmpty();
        assertThat(imports.lister(new ListerVersionsBudgetInput(jeu.exercice2027, PageRequest.of(0, 10))).content()).isEmpty();
    }

    @Test
    @DisplayName("Doublon dans le fichier : les deux lignes sont signalées, chacune citant l'autre")
    void doublons() {
        assertThat(messages(VACCINS, SUIVI, VACCINS)).hasSize(2)
                .anyMatch(m -> m.startsWith("Ligne 2") && m.endsWith("ligne 4"))
                .anyMatch(m -> m.startsWith("Ligne 4") && m.endsWith("ligne 2"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-5000", "1500.5", "douze"})
    @DisplayName("Un montant négatif, décimal ou illisible est refusé : entiers positifs en FCFA")
    void montants(String credit) {
        assertThat(messages(new Object[]{"IT_NDOKAYO", "IT-P01-A01-01-T01", "IT-6043", "IT-RP", credit, null}))
                .singleElement().asString().contains("Ligne 2", "entiers positifs en FCFA");
    }

    @Test
    @DisplayName("Toutes les erreurs d'une ligne sont rendues : structure, élément détaillé, nature, source, crédit")
    void toutesLesErreurs() {
        assertThat(messages(new Object[]{"NULLE_PART", "IT-P01-A01", "9999", null, null, null},
                new Object[]{"IT_NDOKAYO", "IT-P01-A01-01-T01", "IT-6043", null, 5, null}))
                .hasSize(5).anyMatch(m -> m.contains("structure NULLE_PART inconnue"))
                .anyMatch(m -> m.contains("se détaille en éléments plus fins"))
                .anyMatch(m -> m.contains("nature 9999 inconnue"))
                .anyMatch(m -> m.contains("crédit absent"))
                .anyMatch(m -> m.startsWith("Ligne 3") && m.contains("source de financement obligatoire"));
    }

    @Test
    @DisplayName("Une ligne déjà budgétée est refusée ; le compte comptable vaut pour le code de la nature")
    void existante() {
        jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 1L);
        assertThat(messages(VACCINS)).singleElement().asString().contains("a déjà une ligne dans le budget 2027, avec un autre crédit");
        assertThat(imports.analyser(demande(classeur(
                new Object[]{"it_yaounde", "IT-P01-A01-01-T01", "IT6043", "it-rp", 5, null}))).valide()).isTrue();
    }

    @Test
    @DisplayName("Fichier complété et réimporté : les lignes déjà au budget à l'identique sont passées, seules les nouvelles se créent")
    void complete() {
        jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        assertThat(imports.analyser(demande(classeur(VACCINS))).erreurs()).extracting(ErreurBudget::code)
                .as("rien de nouveau").containsExactly("BUDGET_DEJA_IMPORTE");

        RapportBudgetOutput apercu = imports.analyser(demande(classeur(VACCINS, SUIVI)));
        assertThat(apercu.valide()).isTrue();
        assertThat(apercu.nbLignes()).as("lignes lues").isEqualTo(2);
        assertThat(apercu.dejaAuBudget()).isEqualTo(1);
        assertThat(apercu.totalCharges()).as("les nouvelles seulement").isEqualTo(3_000_000L);

        SubmissionOutput demande = imports.initImporter(demande(classeur(VACCINS, SUIVI)));
        connecte(VALIDATEUR);
        imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null));
        assertThat(lignes.findByExerciceId(jeu.exercice2027)).hasSize(2);
        assertThat(imports.lister(new ListerVersionsBudgetInput(jeu.exercice2027, PageRequest.of(0, 10))).content())
                .singleElement().satisfies(v -> assertThat(v.etat()).isEqualTo(EtatVersionBudget.VALIDEE));
    }

    @Test
    @DisplayName("Une ligne saisie à l'identique entre l'import et la décision fait aussi refuser la validation")
    void perimeALIdentique() {
        SubmissionOutput demande = imports.initImporter(demande(classeur(VACCINS, SUIVI)));
        jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        connecte(VALIDATEUR);
        assertThatThrownBy(() -> imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null)))
                .isInstanceOf(ConflitMetierException.class).hasFieldOrPropertyWithValue("code", "IMPORT_PERIME");
        assertThat(lignes.findByExerciceId(jeu.exercice2027)).hasSize(1);
    }

    @Test
    @DisplayName("Une ligne créée entre l'import et la décision fait refuser la validation ; le rejet reste possible")
    void perime() {
        SubmissionOutput demande = imports.initImporter(demande(classeur(VACCINS, SUIVI)));
        jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 1L);
        connecte(VALIDATEUR);
        assertThatThrownBy(() -> imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null)))
                .isInstanceOf(ConflitMetierException.class).hasMessageContaining("ont changé depuis l'import");
        imports.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.REJECTED, "À reprendre"));
        assertThat(lignes.findByExerciceId(jeu.exercice2027)).hasSize(1);
        assertThat(imports.lister(new ListerVersionsBudgetInput(jeu.exercice2027, PageRequest.of(0, 10))).content())
                .singleElement().satisfies(v -> assertThat(v.motifRejet()).isEqualTo("À reprendre"));
    }

    @Test
    @DisplayName("Exercice approuvé, fichier illisible, onglet absent : refus explicites")
    void refus() {
        assertThat(imports.analyser(demande(new MockMultipartFile("fichier", "x.xlsx", null, "pas un classeur".getBytes())))
                .erreurs()).extracting(ErreurBudget::code).containsExactly("FICHIER_ILLISIBLE");
        assertThat(imports.analyser(demande(classeur())).erreurs()).extracting(ErreurBudget::code)
                .containsExactly("FICHIER_VIDE");
        jeu.exerciceA(EtatExercice.APPROUVE_CA);
        MockMultipartFile fichier = classeur(VACCINS);
        assertThatThrownBy(() -> imports.analyser(demande(fichier))).isInstanceOf(ConflitMetierException.class);
    }

    @Test
    @DisplayName("Une version ne se lit pas depuis une unité, et une unité n'importe que ses lignes")
    void perimetre() {
        connecteEnUnite(jeu.titulaire(jeu.duo, "Awa", "Bello"));
        assertThat(messages(VACCINS, SUIVI)).containsExactly("Ligne 3 : structure IT_YAOUNDE hors de votre périmètre");
        assertThatThrownBy(() -> imports.lister(new ListerVersionsBudgetInput(jeu.exercice2027, PageRequest.of(0, 10))))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Le modèle rempli tel quel se relit : onglets attendus, codes des référentiels actifs")
    void modele() throws Exception {
        try (Workbook modele = WorkbookFactory.create(new ByteArrayInputStream(imports.modele().contenu()))) {
            assertThat(modele.getSheet("Structures").getRow(1).getCell(0).getStringCellValue()).startsWith("IT_");
            Row ligne = modele.getSheet("Budget").getRow(1);
            Object[] valeurs = VACCINS;
            for (int c = 0; c < 4; c++) {
                ligne.createCell(c).setCellValue((String) valeurs[c]);
            }
            ligne.createCell(4).setCellValue(10_000_000);
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            modele.write(sortie);
            RapportBudgetOutput rapport = imports.analyser(demande(
                    new MockMultipartFile("fichier", "modele.xlsx", null, sortie.toByteArray())));
            assertThat(rapport.erreurs()).isEmpty();
            assertThat(rapport.nbLignes()).isEqualTo(1);
        }
    }
}
