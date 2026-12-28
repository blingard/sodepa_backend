package com.sodepa.erp.budgetaire.situation;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.situation.application.AxeSituation;
import com.sodepa.erp.budgetaire.situation.application.inputs.ExporterSituationInput;
import com.sodepa.erp.budgetaire.situation.application.inputs.SituationInput;
import com.sodepa.erp.budgetaire.situation.application.outputs.GroupeSituationOutput;
import com.sodepa.erp.budgetaire.situation.application.outputs.MontantsSituation;
import com.sodepa.erp.budgetaire.situation.application.outputs.SituationOutput;
import com.sodepa.erp.budgetaire.situation.infrastructure.adapter.SituationBudgetaireAdapter;
import com.sodepa.erp.share.erreurs.RequeteInvalideException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-110 et US-BUD-224 : totaux exacts par axe, filtres, périmètre, taux et export. */
class SituationBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private TestEntityManager em;
    @Autowired private SituationBudgetaireAdapter situation;

    private JeuBudgetaire jeu;
    private UUID yaounde;
    private UUID vaccinsNdokayo;

    @BeforeEach
    void budget() {
        jeu = JeuBudgetaire.enBase(em);
        yaounde = jeu.ajouterStructure("IT_YAOUNDE", "Abattoir de Yaoundé");
        vaccinsNdokayo = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 3_000_000L);
        jeu.ligne(jeu.suiviSanitaire, jeu.ventesBovins, 45_000_000L);
        jeu.ligne(yaounde, jeu.achatVaccins, jeu.produitsVeterinaires, 4_000_000L);
        // Ligne ouverte à 10 M : 1 M mis de côté, 8,1 M engagés, 2 M liquidés, 500 000 payés.
        em.getEntityManager().createNativeQuery("INSERT INTO budget_ligne_situation"
                        + " (ligne_id, credit_ouvert, mis_de_cote, engage, liquide, paye, realise)"
                        + " VALUES (:id, 10000000, 1000000, 8100000, 2000000, 500000, 0)")
                .setParameter("id", vaccinsNdokayo).executeUpdate();
    }

    private SituationInput par(AxeSituation axe) {
        return new SituationInput(jeu.exercice2027, axe, null, null, null, null, null);
    }

    @Test
    @DisplayName("Par programme : l'arbre jusqu'à la tâche, chaque nœud total de sa branche, dépenses et recettes séparées")
    void parProgramme() {
        SituationOutput s = situation.consulter(par(null));

        assertThat(s.axe()).isEqualTo(AxeSituation.PROGRAMME);
        assertThat(s.depenses().creditInitial()).isEqualTo(17_000_000L);
        assertThat(s.recettes().creditInitial()).isEqualTo(45_000_000L);
        GroupeSituationOutput programme = s.groupes().getFirst();
        assertThat(programme.code()).isEqualTo("IT-P01");
        assertThat(programme.depenses()).isEqualTo(s.depenses());
        GroupeSituationOutput action = programme.enfants().getFirst();
        assertThat(action.enfants()).extracting(GroupeSituationOutput::code)
                .containsExactly("IT-P01-A01-01", "IT-P01-A01-02");
        GroupeSituationOutput tache = action.enfants().getFirst().enfants().getFirst();
        assertThat(tache.code()).isEqualTo("IT-P01-A01-01-T01");
        assertThat(tache.depenses().creditInitial()).isEqualTo(14_000_000L);
        assertThat(tache.enfants()).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(AxeSituation.class)
    @DisplayName("Sur tout axe, la somme des regroupements est le total de l'exercice")
    void sommeExacte(AxeSituation axe) {
        SituationOutput s = situation.consulter(par(axe));
        assertThat(s.groupes().stream().map(GroupeSituationOutput::depenses)
                .reduce(MontantsSituation.AUCUN, MontantsSituation::plus)).isEqualTo(s.depenses());
        assertThat(s.groupes().stream().map(GroupeSituationOutput::recettes)
                .reduce(MontantsSituation.AUCUN, MontantsSituation::plus)).isEqualTo(s.recettes());
        assertThat(s.depenses().engage()).isEqualTo(8_100_000L);
    }

    @Test
    @DisplayName("Taux d'engagement et d'exécution, disponible et reste à payer d'une ligne")
    void taux() {
        GroupeSituationOutput ligne = situation.consulter(par(AxeSituation.LIGNE)).groupes().stream()
                .filter(g -> g.id().equals(vaccinsNdokayo)).findFirst().orElseThrow();
        assertThat(ligne.detail()).isEqualTo("Ranch de Ndokayo");
        assertThat(ligne.depenses().tauxEngagement()).isEqualByComparingTo("81.0");
        assertThat(ligne.depenses().tauxExecution()).isEqualByComparingTo("20.0");
        assertThat(ligne.depenses().disponible()).isEqualTo(900_000L);
        assertThat(ligne.depenses().resteAPayer()).isEqualTo(1_500_000L);
    }

    @Test
    @DisplayName("Regroupée par tâche, une activité sans tâche garde ses crédits ; un élément filtre toute sa branche")
    void niveauxEtFiltre() {
        assertThat(situation.consulter(par(AxeSituation.TACHE)).groupes()).extracting(GroupeSituationOutput::code)
                .containsExactly("IT-P01-A01-01-T01", "IT-P01-A01-02");
        SituationOutput campagne = situation.consulter(new SituationInput(jeu.exercice2027, AxeSituation.STRUCTURE,
                null, jeu.campagneVaccination, null, null, null));
        assertThat(campagne.depenses().creditInitial()).isEqualTo(14_000_000L);
        assertThat(campagne.groupes()).extracting(GroupeSituationOutput::libelle)
                .containsExactly("Ranch de Ndokayo", "Abattoir de Yaoundé");
    }

    @Test
    @DisplayName("Le DUO de Ndokayo ne voit que son unité, à l'écran comme dans l'export")
    void perimetre() throws Exception {
        connecteEnUnite(jeu.titulaire(jeu.duo, "Awa", "Bello"));

        SituationOutput s = situation.consulter(par(AxeSituation.STRUCTURE));
        assertThat(s.perimetreGlobal()).isFalse();
        assertThat(s.groupes()).singleElement().satisfies(g -> assertThat(g.id()).isEqualTo(jeu.structureNdokayo));

        FichierExport fichier = situation.exporter(new ExporterSituationInput(par(AxeSituation.STRUCTURE), FormatExport.XLSX));
        assertThat(fichier.nomFichier()).isEqualTo("situation-2027-structure.xlsx");
        String texte = texte(fichier);
        assertThat(texte).contains("Ranch de Ndokayo", "Limité aux structures", "Awa Bello").doesNotContain("Yaoundé");
    }

    @Test
    @DisplayName("Export PDF ; format et exercice obligatoires, exercice inconnu en 404")
    void exportEtRefus() {
        FichierExport pdf = situation.exporter(new ExporterSituationInput(par(AxeSituation.PROGRAMME), FormatExport.PDF));
        assertThat(new String(pdf.contenu(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThatThrownBy(() -> situation.exporter(new ExporterSituationInput(par(null), null)))
                .isInstanceOf(RequeteInvalideException.class);
        assertThatThrownBy(() -> situation.consulter(new SituationInput(null, null, null, null, null, null, null)))
                .isInstanceOf(RequeteInvalideException.class);
        assertThatThrownBy(() -> situation.consulter(new SituationInput(UUID.randomUUID(), null, null, null, null, null, null)))
                .isInstanceOf(RessourceIntrouvableException.class);
    }

    private static String texte(FichierExport fichier) throws Exception {
        try (var classeur = WorkbookFactory.create(new ByteArrayInputStream(fichier.contenu()))) {
            StringBuilder texte = new StringBuilder();
            classeur.getSheetAt(0).forEach(r -> r.forEach(c -> texte.append(c).append(' ')));
            return texte.toString();
        }
    }
}
