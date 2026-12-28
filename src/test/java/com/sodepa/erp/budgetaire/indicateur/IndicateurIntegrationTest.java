package com.sodepa.erp.budgetaire.indicateur;

import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.indicateur.application.inputs.IndicateursInput;
import com.sodepa.erp.budgetaire.indicateur.application.inputs.SaisirValeurIndicateurInput;
import com.sodepa.erp.budgetaire.indicateur.application.outputs.IndicateurSuiviOutput;
import com.sodepa.erp.budgetaire.indicateur.infrastructure.adapter.IndicateurAdapter;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.ElementProgrammatiqueEntity;
import com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities.IndicateurElement;
import com.sodepa.erp.budgetaire.rapport.application.inputs.ExporterRapportInput;
import com.sodepa.erp.budgetaire.rapport.application.inputs.GenererRapportsInput;
import com.sodepa.erp.budgetaire.rapport.application.outputs.RapportDetailOutput;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.budgetaire.recette.AvecBudgetEnCours;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import com.sodepa.erp.utils.Permissions;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("US-BUD-406 — Indicateurs et rapport trimestriel de performance")
class IndicateurIntegrationTest extends AvecBudgetEnCours {

    private static final String COUVERTURE = "Taux de couverture vaccinale";

    @Autowired private IndicateurAdapter indicateurs;
    @Autowired private RapportAdapter rapports;
    @Autowired private RapportRepository rapportRepository;

    private String responsable;

    /** Le programme a un responsable ; sa campagne de vaccination vise 95 % du cheptel. */
    @BeforeEach
    void poserLIndicateur() {
        responsable = jeu.compte("Hawa", "Programme");
        em.find(ElementProgrammatiqueEntity.class, jeu.programme).setResponsableId(UUID.fromString(responsable));
        em.find(ElementProgrammatiqueEntity.class, jeu.campagneVaccination).setIndicateurs(new ArrayList<>(List.of(
                new IndicateurElement(COUVERTURE, "%", new BigDecimal("95")),
                new IndicateurElement("Doses administrées", "doses", new BigDecimal("120000")))));
        em.flush();
        em.clear();
        pouvoir(Permissions.SAISIR_BUDGET_INDICATEUR, () -> connecte());
        pouvoir(Permissions.ETABLIR_BUDGET_RAPPORT, () -> AGENT_SB);
    }

    private IndicateurSuiviOutput saisir(int trimestre, String indicateur, String valeur) {
        return indicateurs.saisirValeur(new SaisirValeurIndicateurInput(2026, trimestre, jeu.campagneVaccination,
                indicateur, new BigDecimal(valeur), "Campagne en cours"));
    }

    @Test
    @DisplayName("Cible 95 %, atteint 41 % : saisi par le responsable du programme, taux d'atteinte 43,16 %")
    void saisie() {
        connecte(responsable);
        assertThat(saisir(3, COUVERTURE, "41")).satisfies(i -> {
            assertThat(i.tauxAtteinte()).isEqualByComparingTo("43.16");
            assertThat(i.commentaire()).isEqualTo("Campagne en cours");
        });
        saisir(3, COUVERTURE, "44");

        assertThat(indicateurs.listerIndicateurs(new IndicateursInput(2026, 3)))
                .filteredOn(i -> i.elementId().equals(jeu.campagneVaccination)).hasSize(2)
                .allSatisfy(i -> assertThat(i.modifiable()).isTrue())
                .extracting(IndicateurSuiviOutput::indicateur, i -> i.valeur() == null ? null : i.valeur().intValue())
                .containsExactlyInAnyOrder(tuple(COUVERTURE, 44), tuple("Doses administrées", null));
        assertThat(indicateurs.listerIndicateurs(new IndicateursInput(2026, 2)))
                .filteredOn(i -> i.elementId().equals(jeu.campagneVaccination))
                .allSatisfy(i -> assertThat(i.valeur()).as("un autre trimestre").isNull());
    }

    @Test
    @DisplayName("Seuls le responsable et le Service du Budget saisissent")
    void quiSaisit() {
        connecteEnUnite(csafc);
        assertThatThrownBy(() -> saisir(3, COUVERTURE, "41")).isInstanceOf(AccesRefuseException.class);
        assertThat(indicateurs.listerIndicateurs(new IndicateursInput(2026, 3)))
                .allSatisfy(i -> assertThat(i.modifiable()).isFalse());
        connecte(AGENT_SB);
        assertThat(saisir(3, COUVERTURE, "41").valeur()).isEqualByComparingTo("41");
    }

    @Test
    @DisplayName("Trimestre à venir, valeur négative, indicateur inconnu : refus")
    void refusMetier() {
        connecte(AGENT_SB);
        assertThatThrownBy(() -> indicateurs.saisirValeur(new SaisirValeurIndicateurInput(2027, 1,
                jeu.campagneVaccination, COUVERTURE, BigDecimal.TEN, null))).satisfies(refus("TRIMESTRE_A_VENIR"));
        assertThatThrownBy(() -> saisir(3, COUVERTURE, "-1")).satisfies(refus("VALEUR_OBLIGATOIRE"));
        assertThatThrownBy(() -> saisir(3, "Autre", "1")).isInstanceOf(RessourceIntrouvableException.class);
        assertThatThrownBy(() -> indicateurs.listerIndicateurs(new IndicateursInput(2026, 5)))
                .satisfies(refus("TRIMESTRE_OBLIGATOIRE"));
    }

    @Test
    @DisplayName("Rapport du 3e trimestre : crédits par élément, atteint ou « non renseigné », puis figé")
    void rapportTrimestriel() throws Exception {
        engager("BE-V", vaccins2026, 6_000_000L, LocalDate.of(2026, 6, 30));
        liquider("LIQ-V", "BE-V", vaccins2026, 4_000_000L, LocalDate.of(2026, 7, 1));
        connecte(AGENT_SB);
        saisir(3, COUVERTURE, "41");
        assertThat(rapports.genererRapports(new GenererRapportsInput(TypeRapport.TRIMESTRIEL, 2026, 3)).crees()).isEqualTo(1);
        UUID id = rapportRepository.trouver(TypeRapport.TRIMESTRIEL, exercice2026, 3, null).orElseThrow().getId();

        RapportDetailOutput r = rapports.consulterRapport(id);

        assertThat(r.rapport().echeance()).as("la procédure n'en fixe pas").isNull();
        assertThat(r.contenu().depenses().engagePeriode()).as("engagé au 2e trimestre").isZero();
        assertThat(r.contenu().depenses().liquidePeriode()).isEqualTo(4_000_000L);
        assertThat(r.contenu().elements()).filteredOn(e -> e.elementId().equals(jeu.programme)).singleElement()
                .satisfies(e -> assertThat(e.depenses().credit()).as("tout ce que porte le programme").isEqualTo(14_400_000L));
        assertThat(r.contenu().elements()).filteredOn(e -> e.elementId().equals(jeu.campagneVaccination)).singleElement()
                .satisfies(e -> {
                    assertThat(e.depenses().tauxExecution()).isEqualByComparingTo("33.33");
                    assertThat(e.indicateurs()).hasSize(2);
                });
        try (XSSFWorkbook classeur = new XSSFWorkbook(new ByteArrayInputStream(rapports.exporterRapport(
                new ExporterRapportInput(id, FormatExport.XLSX)).contenu()))) {
            StringBuilder texte = new StringBuilder();
            classeur.getSheetAt(1).forEach(l -> l.forEach(c -> texte.append(c).append('|')));
            assertThat(texte).contains(COUVERTURE + "|95 %|41 %|", "Non renseigné");
        }

        rapports.remettreRapport(id);
        assertThatThrownBy(() -> saisir(3, COUVERTURE, "95")).satisfies(refus("RAPPORT_REMIS"));
    }
}
