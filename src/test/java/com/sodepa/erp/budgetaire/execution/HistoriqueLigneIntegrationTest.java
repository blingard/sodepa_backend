package com.sodepa.erp.budgetaire.execution;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.ExporterHistoriqueInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.HistoriqueLigneInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.MouvementLigneOutput;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.HistoriqueLigneAdapter;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeOperation;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.user.infrastructure.entities.NatureCompte;
import com.sodepa.erp.user.infrastructure.entities.UtilisateurEntity;
import com.sodepa.erp.utils.PageRecord;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-114 sur une base réelle : l'historique d'une ligne lu dans le journal,
 * dans l'ordre du journal, et son export.
 *
 * <p>
 * Comme {@link ExecutionBudgetaireIntegrationTest}, hors transaction : le
 * journal s'écrit dans des transactions propres ({@code REQUIRES_NEW}) qui ne
 * verraient pas un jeu resté dans la transaction annulée d'un test ordinaire.
 * L'horloge est figée : toutes les opérations partagent le même instant, ce
 * qui éprouve l'ordre par numéro d'opération.
 * </p>
 */
@DisplayName("US-BUD-114 — historique d'une ligne et export sur PostgreSQL")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class HistoriqueLigneIntegrationTest extends BudgetaireIntegrationTest {

    private static final long DIX_MILLIONS = 10_000_000L;

    @Autowired private ExecutionBudgetaire execution;
    @Autowired private HistoriqueLigneAdapter historique;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;
    private UUID suivi;
    private UUID chefBudget;

    @BeforeEach
    void preparer() {
        jeu = enTransaction(() -> JeuBudgetaire.enBase(em));
        vaccins = enTransaction(() -> jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, DIX_MILLIONS));
        suivi = enTransaction(() -> jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_500_000L));
        enTransaction(() -> {
            jeu.exerciceA(EtatExercice.EXECUTOIRE);
            return null;
        });
        chefBudget = UUID.fromString(CHEF_BUDGET);
        enTransaction(() -> em.persist(UtilisateurEntity.builder().id(chefBudget).username("awa.bello.historique")
                .nom("Bello").prenom("Awa").email("awa.bello@historique.sodepa.cm").iam(UUID.randomUUID())
                .actif(true).natureCompte(NatureCompte.EMPLOYE).build()));
    }

    @AfterEach
    void nettoyer() {
        enTransaction(() -> {
            jeu.effacer();
            UtilisateurEntity u = em.find(UtilisateurEntity.class, chefBudget);
            if (u != null) {
                em.remove(u);
            }
            return null;
        });
    }

    private <T> T enTransaction(Supplier<T> action) {
        return new TransactionTemplate(transactions).execute(statut -> action.get());
    }

    /**
     * Ouverture des deux lignes par le chef du budget, puis, par le validateur
     * (sans fiche utilisateur) : visa de 2,4 M, engagement de 2,3 M sur ce
     * visa, correction de l'engagement.
     */
    private void derouler() {
        connecte(CHEF_BUDGET);
        execution.ouvrir(new OperationInput("ouverture-2027", new PieceOrigine("BUDGET", "DECISION_EXECUTOIRE",
                "DE-2027"), null, List.of(new Imputation(vaccins, DIX_MILLIONS),
                new Imputation(suivi, 2_500_000L)))).exigerAcceptee();
        connecte(VALIDATEUR);
        execution.mettreDeCote(new OperationInput("DA-001", new PieceOrigine("ACHATS", "DEMANDE_ACQUISITION",
                "DA-001"), null, List.of(new Imputation(vaccins, 2_400_000L)))).exigerAcceptee();
        execution.engager(new EngagementInput("BE-001", new PieceOrigine("ACHATS", "BON_ENGAGEMENT", "BE-001"),
                null, "DA-001", List.of(new Imputation(vaccins, 2_300_000L)))).exigerAcceptee();
        execution.corriger(new CorrectionInput("COR-BE-001", new PieceOrigine("ACHATS", "BON_ENGAGEMENT", "BE-001"),
                null, "BE-001", "Bon saisi sur la mauvaise ligne")).exigerAcceptee();
        connecte(CHEF_BUDGET);
    }

    private List<MouvementLigneOutput> tout(UUID ligne) {
        return historique.historique(new HistoriqueLigneInput(ligne, PageRequest.of(0, 100))).content();
    }

    @Test
    @DisplayName("Du plus récent au plus ancien, dans l'ordre du journal, même quand les opérations partagent leur instant")
    void ordreDuJournal() {
        derouler();

        List<MouvementLigneOutput> mouvements = tout(vaccins);

        assertThat(mouvements).extracting(MouvementLigneOutput::typeOperation).containsSubsequence(
                TypeOperation.CORRECTION, TypeOperation.ENGAGEMENT, TypeOperation.MISE_DE_COTE, TypeOperation.OUVERTURE);
        assertThat(mouvements.getFirst().typeOperation()).isEqualTo(TypeOperation.CORRECTION);
        assertThat(mouvements.getLast().typeOperation()).isEqualTo(TypeOperation.OUVERTURE);
        for (int i = 1; i < mouvements.size(); i++) {
            assertThat(mouvements.get(i).numeroOperation()).isLessThanOrEqualTo(mouvements.get(i - 1).numeroOperation());
        }
        assertThat(mouvements.getFirst().disponibleApres())
                .as("le plus récent porte le disponible actuel")
                .isEqualTo(execution.situation(vaccins).disponible());
    }

    @Test
    @DisplayName("Chaque mouvement porte sa pièce, son montant signé, le disponible après lui et son auteur")
    void contenuDesMouvements() {
        derouler();

        List<MouvementLigneOutput> mouvements = tout(vaccins);

        MouvementLigneOutput ouverture = mouvements.getLast();
        assertThat(ouverture.type()).isEqualTo(TypeMouvement.OUVERTURE);
        assertThat(ouverture.montant()).isEqualTo(DIX_MILLIONS);
        assertThat(ouverture.disponibleApres()).isEqualTo(DIX_MILLIONS);
        assertThat(ouverture.pieceModule()).isEqualTo("BUDGET");
        assertThat(ouverture.pieceReference()).isEqualTo("DE-2027");
        assertThat(ouverture.auteurId()).isEqualTo(CHEF_BUDGET);
        assertThat(ouverture.auteurNom()).isEqualTo("Awa Bello");
        assertThat(ouverture.motif()).isNull();

        MouvementLigneOutput visa = mouvements.get(mouvements.size() - 2);
        assertThat(visa.type()).isEqualTo(TypeMouvement.MISE_DE_COTE);
        assertThat(visa.montant()).isEqualTo(2_400_000L);
        assertThat(visa.disponibleApres()).isEqualTo(7_600_000L);
        assertThat(visa.auteurId()).isEqualTo(VALIDATEUR);
        assertThat(visa.auteurNom()).as("auteur sans fiche utilisateur").isNull();

        assertThat(mouvements.getFirst().motif()).isEqualTo("Bon saisi sur la mauvaise ligne");
        assertThat(mouvements).filteredOn(m -> m.typeOperation() == TypeOperation.CORRECTION)
                .extracting(MouvementLigneOutput::montant)
                .as("la correction annule l'engagement : somme nulle avec lui")
                .containsExactlyInAnyOrderElementsOf(mouvements.stream()
                        .filter(m -> m.typeOperation() == TypeOperation.ENGAGEMENT)
                        .map(m -> -m.montant()).toList());
    }

    @Test
    @DisplayName("Seuls les mouvements de la ligne, paginés")
    void seulementLaLigneEtPagine() {
        derouler();

        assertThat(tout(suivi)).singleElement().satisfies(m -> {
            assertThat(m.type()).isEqualTo(TypeMouvement.OUVERTURE);
            assertThat(m.montant()).isEqualTo(2_500_000L);
        });

        int total = tout(vaccins).size();
        PageRecord<MouvementLigneOutput> page = historique.historique(
                new HistoriqueLigneInput(vaccins, PageRequest.of(0, 2)));
        assertThat(page.content()).hasSize(2);
        assertThat(page.totalElements()).isEqualTo(total);
        assertThat(page.content().getFirst().typeOperation()).isEqualTo(TypeOperation.CORRECTION);
    }

    @Test
    @DisplayName("Ligne sans mouvement : historique vide ; ligne inconnue : 404")
    void videOuInconnue() {
        assertThat(tout(vaccins)).isEmpty();

        assertThatThrownBy(() -> tout(UUID.randomUUID())).isInstanceOf(RessourceIntrouvableException.class);
    }

    @Test
    @DisplayName("Export Excel : la ligne, l'édition, puis un mouvement par ligne avec des montants numériques")
    void exportExcel() throws IOException {
        derouler();
        int total = tout(vaccins).size();

        FichierExport fichier = historique.exporterHistorique(new ExporterHistoriqueInput(vaccins, FormatExport.XLSX));

        assertThat(fichier.nomFichier()).matches("historique-[A-Za-z0-9._-]+-2027\\.xlsx");
        assertThat(fichier.typeMime()).isEqualTo(FormatExport.XLSX.typeMime());
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(fichier.contenu()))) {
            Sheet feuille = classeur.getSheetAt(0);
            DataFormatter formatteur = new DataFormatter();
            List<String> premieresCellules = new ArrayList<>();
            int entete = -1;
            for (Row r : feuille) {
                String texte = formatteur.formatCellValue(r.getCell(0));
                premieresCellules.add(texte);
                if ("N°".equals(texte)) {
                    entete = r.getRowNum();
                }
            }
            assertThat(premieresCellules).anyMatch(t -> t.startsWith("Édité le 30/11/2026 à 10:00 par "));
            assertThat(entete).as("ligne d'en-tête").isPositive();
            assertThat(feuille.getLastRowNum() - entete).isEqualTo(total);

            Row derniere = feuille.getRow(feuille.getLastRowNum());
            assertThat(derniere.getCell(5).getCellType()).isEqualTo(CellType.NUMERIC);
            assertThat(derniere.getCell(5).getNumericCellValue()).isEqualTo((double) DIX_MILLIONS);
            assertThat(derniere.getCell(9).getStringCellValue()).isEqualTo("Awa Bello");
        }
    }

    @Test
    @DisplayName("Export PDF : un PDF lisible ; sans format : 400")
    void exportPdfEtFormatObligatoire() throws IOException {
        derouler();

        FichierExport fichier = historique.exporterHistorique(new ExporterHistoriqueInput(vaccins, FormatExport.PDF));

        assertThat(new String(fichier.contenu(), 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        assertThat(fichier.nomFichier()).endsWith(".pdf");
        try (PdfReader lecteur = new PdfReader(fichier.contenu())) {
            assertThat(lecteur.getNumberOfPages()).isGreaterThanOrEqualTo(1);
        }

        assertThatThrownBy(() -> historique.exporterHistorique(new ExporterHistoriqueInput(vaccins, null)))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("FORMAT_OBLIGATOIRE"));
    }
}
