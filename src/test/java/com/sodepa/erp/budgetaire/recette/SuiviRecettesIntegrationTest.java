package com.sodepa.erp.budgetaire.recette;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.etat.application.inputs.ExporterListeInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.RapprochementEcriture;
import com.sodepa.erp.budgetaire.recette.application.inputs.FicheRecettesInput;
import com.sodepa.erp.budgetaire.recette.application.inputs.RapprochementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.FicheRecettesOutput;
import com.sodepa.erp.budgetaire.recette.application.outputs.RapprochementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.FicheRecettesAdapter;
import com.sodepa.erp.budgetaire.recette.infrastructure.adapter.RapprochementMensuelAdapter;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.JournalEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.CodeJournal;
import com.sodepa.erp.utils.StatutEcriture;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("US-BUD-402 — Fiche mensuelle des recettes et rapprochement")
class SuiviRecettesIntegrationTest extends AvecBudgetEnCours {

    @Autowired private FicheRecettesAdapter fiches;
    @Autowired private RapprochementMensuelAdapter rapprochements;
    @Autowired private RapprochementEcriture rapprochementEcriture;
    @Autowired private LiquidationAdapter liquidations;

    private JournalEntity journal;

    @Nested
    @DisplayName("Fiche mensuelle")
    class Fiche {

        @Test
        @DisplayName("Du mois, cumul et taux par nature ; les encaissements à imputer sont annoncés à part")
        void duMois() {
            encaisser("Q-1", 2_000_000L, LocalDate.of(2026, 9, 3));
            encaisser("Q-2", 4_500_000L, OCTOBRE);
            encaisser("Q-3", 1_000_000L, LocalDate.of(2026, 11, 2));
            encaissements.constater(recette("Q-4", structureFaro, jeu.ventesBovins, 700_000L, OCTOBRE));

            FicheRecettesOutput f = fiches.consulterFiche(new FicheRecettesInput(2026, 10, null));

            assertThat(f.periode()).isEqualTo("octobre 2026");
            assertThat(f.total()).satisfies(t -> {
                assertThat(t.prevision()).isEqualTo(120_000_000L);
                assertThat(t.duMois()).isEqualTo(4_500_000L);
                assertThat(t.cumul()).as("sans novembre").isEqualTo(6_500_000L);
                assertThat(t.taux()).isEqualByComparingTo("5.42");
            });
            assertThat(f.parNature()).singleElement()
                    .satisfies(n -> assertThat(n.montants()).isEqualTo(f.total()));
            assertThat(f.nombreAImputer()).isEqualTo(1);
            assertThat(f.montantAImputer()).isEqualTo(700_000L);
        }

        @Test
        @DisplayName("Le CSAFC lit la fiche de son unité, sans les autres")
        void perimetre() {
            ligne(structureFaro, jeu.suiviSanitaire, jeu.ventesBovins, 50_000_000L);
            assertThat(fiches.consulterFiche(new FicheRecettesInput(2026, 10, null)).total().prevision())
                    .isEqualTo(170_000_000L);
            connecteEnUnite(csafc);

            FicheRecettesOutput f = fiches.consulterFiche(new FicheRecettesInput(2026, 10, null));

            assertThat(f.perimetreGlobal()).isFalse();
            assertThat(f.lignes()).singleElement().satisfies(l -> assertThat(l.ligneId()).isEqualTo(ventes2026));
        }

        @Test
        @DisplayName("Exports : une rangée par ligne, un total par nature et un total général")
        void exports() throws Exception {
            encaisser("Q-2", 4_500_000L, OCTOBRE);
            FichierExport excel = fiches.exporterFiche(new ExporterListeInput<>(new FicheRecettesInput(2026, 10, null),
                    FormatExport.XLSX));

            assertThat(excel.nomFichier()).startsWith("fiche-recettes-2026-10-").endsWith(".xlsx");
            assertThat(texte(excel)).contains("Mois : octobre 2026", "Total Ventes de bovins", "TOTAL DES RECETTES");
            assertThat(fiches.exporterFiche(new ExporterListeInput<>(new FicheRecettesInput(2026, 10, null),
                    FormatExport.PDF)).contenu()).startsWith("%PDF".getBytes());
        }
    }

    @Nested
    @DisplayName("Rapprochement")
    class Rapprochement {

        @Test
        @DisplayName("Recettes : chaque différence est ramenée à sa pièce")
        void recettes() {
            encaisser("Q-1", 4_500_000L, OCTOBRE);
            encaisser("Q-12", 1_000_000L, OCTOBRE);
            encaissements.constater(recette("Q-3", structureFaro, jeu.ventesBovins, 300_000L, OCTOBRE));
            ecriture("VT-1", "Vente de bovins, quittance Q-1", "7011", -4_500_000L, OCTOBRE);
            ecriture("Q-3", "Vente de Faro", "7011", -250_000L, OCTOBRE);
            ecriture("VT-9", "Vente sans quittance", "7011", -200_000L, OCTOBRE);
            ecriture("OD-1", "Reprise de provision", "7811", -900_000L, OCTOBRE);
            ecriture("VT-10", "Vente du mois suivant", "7011", -111_000L, LocalDate.of(2026, 11, 2));

            RapprochementOutput.Volet v = rapprochements.consulterRapprochement(new RapprochementInput(2026, 10)).recettes();

            assertThat(v.budget()).isEqualTo(5_500_000L);
            assertThat(v.tresorerie()).isEqualTo(5_800_000L);
            assertThat(v.comptabilite()).as("la reprise, calculée, n'est pas une recette").isEqualTo(4_950_000L);
            assertThat(v.ecarts()).extracting(RapprochementOutput.Ecart::type, RapprochementOutput.Ecart::piece)
                    .containsExactlyInAnyOrder(
                            tuple(RapprochementOutput.TypeEcart.ENCAISSEMENT_A_IMPUTER, "Q-3"),
                            tuple(RapprochementOutput.TypeEcart.ENCAISSEMENT_NON_COMPTABILISE, "Q-12"),
                            tuple(RapprochementOutput.TypeEcart.MONTANTS_DIFFERENTS, "Q-3"),
                            tuple(RapprochementOutput.TypeEcart.PRODUIT_SANS_ENCAISSEMENT, "VT-9"));
        }

        @Test
        @DisplayName("Dépenses : liquidé, payé et comptabilisé du mois, liquidation par liquidation")
        void depenses() {
            engager("BE-A", vaccins2026, 900_000L, OCTOBRE);
            liquider("LIQ-A", "BE-A", vaccins2026, 900_000L, OCTOBRE);
            payer("PAI-A", "BE-A", vaccins2026, 400_000L, OCTOBRE);
            ecriture("HA-5", "Facture sans liquidation", "6042", 60_000L, OCTOBRE);
            ecriture("OD-2", "Dotation aux amortissements", "6813", 5_000_000L, OCTOBRE);

            RapprochementOutput.Volet v = rapprochements.consulterRapprochement(new RapprochementInput(2026, 10)).depenses();

            assertThat(v.budget()).isEqualTo(900_000L);
            assertThat(v.tresorerie()).isEqualTo(400_000L);
            assertThat(v.comptabilite()).isEqualTo(60_000L);
            assertThat(v.ecarts()).extracting(RapprochementOutput.Ecart::type, RapprochementOutput.Ecart::piece)
                    .containsExactlyInAnyOrder(
                            tuple(RapprochementOutput.TypeEcart.LIQUIDATION_ET_PAIEMENT, "BE-A"),
                            tuple(RapprochementOutput.TypeEcart.LIQUIDATION_NON_COMPTABILISEE, "LIQ-A"),
                            tuple(RapprochementOutput.TypeEcart.CHARGE_SANS_LIQUIDATION, "HA-5"));
        }

        @Test
        @DisplayName("Liquidation constatée par son écriture : plus d'écart avec la comptabilité")
        void liquidationComptabilisee() {
            UUID bon = bonSigne(vaccins2026, 500_000L);
            LocalDate aujourdhui = LocalDate.of(2026, 11, 30);
            String numero = liquidations.liquider(new LiquiderInput(bon, null, "F-77", aujourdhui, 500_000L, false, null,
                    Map.of(TypePiece.FACTURE, pdf("f")))).numero();
            rapprochementEcriture.rapprocher(ecriture("HA-6", "Contrat " + numero, "6042", 500_000L, aujourdhui));
            connecte(CHEF_BUDGET);

            RapprochementOutput.Volet v = rapprochements.consulterRapprochement(new RapprochementInput(2026, 11)).depenses();

            assertThat(v.comptabilite()).isEqualTo(500_000L);
            assertThat(v.ecarts()).extracting(RapprochementOutput.Ecart::type)
                    .containsExactly(RapprochementOutput.TypeEcart.LIQUIDATION_ET_PAIEMENT);
        }

        @Test
        @DisplayName("Réservé à qui voit toutes les structures ; s'exporte")
        void accesEtExport() throws Exception {
            encaisser("Q-12", 1_000_000L, OCTOBRE);
            assertThat(texte(rapprochements.exporterRapprochement(new ExporterListeInput<>(
                    new RapprochementInput(2026, 10), FormatExport.XLSX))))
                    .contains("TOTAL DU MOIS", "Encaissement sans écriture", "Q-12");
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> rapprochements.consulterRapprochement(new RapprochementInput(2026, 10)))
                    .isInstanceOf(AccesRefuseException.class);
        }
    }

    /** Écriture validée à deux lignes ; montant positif au débit du compte, négatif à son crédit. */
    private EcritureEntity ecriture(String piece, String libelle, String compte, long montant, LocalDate date) {
        if (journal == null) {
            journal = em.getEntityManager().createQuery("select j from JournalEntity j", JournalEntity.class)
                    .getResultStream().findFirst().orElseGet(() -> em.persist(JournalEntity.builder()
                            .id(UUID.randomUUID()).code(CodeJournal.OD).intitule("Opérations diverses").typeJournal("OD")
                            .build()));
        }
        EcritureEntity e = EcritureEntity.builder().id(UUID.randomUUID())
                .journal(em.find(JournalEntity.class, journal.getId())).numeroPiece(piece).libelle(libelle)
                .dateComptable(date).valide(true).statut(StatutEcriture.VALIDE).optimisticVersion(null).build();
        BigDecimal valeur = BigDecimal.valueOf(Math.abs(montant));
        e.addLigne(LigneEcritureEntity.builder().id(UUID.randomUUID()).compteCode(compte).libelleLigne(libelle)
                .debit(montant > 0 ? valeur : BigDecimal.ZERO).credit(montant > 0 ? BigDecimal.ZERO : valeur).build());
        e.addLigne(LigneEcritureEntity.builder().id(UUID.randomUUID()).compteCode("5711").libelleLigne(libelle)
                .debit(montant > 0 ? BigDecimal.ZERO : valeur).credit(montant > 0 ? valeur : BigDecimal.ZERO).build());
        return em.persistAndFlush(e);
    }

    static List<String> texte(FichierExport excel) throws IOException {
        List<String> cellules = new ArrayList<>();
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(excel.contenu()))) {
            DataFormatter format = new DataFormatter();
            classeur.forEach(feuille -> feuille.forEach(ligne -> ligne.forEach(c -> cellules.add(format.formatCellValue(c)))));
        }
        return cellules;
    }
}
