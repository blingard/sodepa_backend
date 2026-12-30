package com.sodepa.erp.budgetaire.transitoire;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.depense.infrastructure.adapter.LignesDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LigneBudgetaireAdapter;
import com.sodepa.erp.budgetaire.ligne.infrastructure.adapter.LignesImputablesAdapter;
import com.sodepa.erp.budgetaire.transitoire.application.inputs.AutoriserRegimeTransitoireInput;
import com.sodepa.erp.budgetaire.transitoire.application.outputs.RegimeTransitoireOutput;
import com.sodepa.erp.budgetaire.transitoire.infrastructure.adapter.RegimeTransitoireAdapter;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-223 : dépenses obligatoires avant la décision exécutoire, un douzième par mois du crédit précédent. */
@DisplayName("US-BUD-223 — régime transitoire")
class RegimeTransitoireIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private RegimeTransitoireAdapter regime;
    @Autowired private MoteurExecution moteur;
    @Autowired private ExecutionBudgetaire execution;
    @Autowired private LigneBudgetaireAdapter lignes;
    @Autowired private TestEntityManager em;

    @Autowired private LignesImputablesAdapter imputables;
    @Autowired private LignesDepense depenses;

    private JeuBudgetaire jeu;
    private UUID salaires;
    private UUID ligneSalaires;
    private UUID ligneVaccins;

    /** Budget 2026 encore en préparation au 30/11/2026, face à un budget 2025 de 960 millions de salaires. */
    @BeforeEach
    void preparer() {
        jeu = JeuBudgetaire.enBase(em);
        salaires = jeu.ajouterNature("6611", "Salaires");
        UUID exercice2025 = jeu.ajouterExercice(2025, EtatExercice.EXECUTOIRE);
        UUID exercice2026 = jeu.ajouterExercice(2026, EtatExercice.EN_PREPARATION);
        jeu.ligneDe(exercice2025, jeu.structureNdokayo, jeu.suiviSanitaire, salaires, 960_000_000L);
        jeu.ligneDe(exercice2025, jeu.structureNdokayo, jeu.achatVaccins, jeu.produitsVeterinaires, 12_000_000L);
        ligneSalaires = jeu.ligneDe(exercice2026, jeu.structureNdokayo, jeu.suiviSanitaire, salaires, 990_000_000L);
        ligneVaccins = jeu.ligneDe(exercice2026, jeu.structureNdokayo, jeu.achatVaccins, jeu.produitsVeterinaires,
                15_000_000L);
    }

    private ResultatOperation engager(String cle, UUID ligne, long montant, LocalDate date, boolean paie) {
        return moteur.executer(DemandeOperation.engagement(new EngagementInput(cle,
                new PieceOrigine("PAIE", "ETAT", cle), date, null, List.of(new Imputation(ligne, montant)), paie)));
    }

    private void autoriser() {
        regime.autoriser(new AutoriserRegimeTransitoireInput(2026, "NS-2026-001", "Budget en attente du CA",
                Set.of(salaires)));
    }

    @Test
    @DisplayName("Sans autorisation, rien ne s'engage avant la décision exécutoire")
    void sansAutorisation() {
        assertThat(engager("P-1", ligneSalaires, 1_000L, null, true).refus().code())
                .isEqualTo("BUDGET_NON_EXECUTOIRE");
    }

    @Test
    @DisplayName("Salaires de janvier : 78 M acceptés dans la limite de 80 M, même pour la paie")
    void salairesDeJanvier() {
        autoriser();
        LocalDate janvier = LocalDate.of(2026, 1, 10);

        engager("P-1", ligneSalaires, 78_000_000L, janvier, true).exigerAcceptee();
        ResultatOperation exces = engager("P-2", ligneSalaires, 2_000_001L, janvier, true);

        assertThat(exces.refus().code()).isEqualTo("PLAFOND_TRANSITOIRE_DEPASSE");
        assertThat(exces.refus().disponible()).isEqualTo(2_000_000L);
        // Février : deux douzièmes, soit 80 M de plus.
        engager("P-3", ligneSalaires, 78_000_000L, LocalDate.of(2026, 2, 10), true).exigerAcceptee();
        // Une date future ne donne pas droit aux mois qui ne sont pas encore échus (11 sur 12 au 30/11).
        assertThat(engager("P-4", ligneSalaires, 730_000_000L, LocalDate.of(2026, 12, 31), true).refus().code())
                .isEqualTo("PLAFOND_TRANSITOIRE_DEPASSE");
    }

    @Test
    @DisplayName("Une dépense hors liste est refusée : les vaccins ne sont pas une dépense obligatoire autorisée")
    void depenseNonObligatoire() {
        autoriser();

        assertThat(engager("BE-1", ligneVaccins, 100_000L, null, false).refus().code())
                .isEqualTo("DEPENSE_NON_OBLIGATOIRE");
    }

    @Test
    @DisplayName("La ligne à imputer affiche le reste de son plafond, celui que le contrôle applique, et zéro hors liste")
    void resteAffiche() {
        assertThat(imputables.imputable(ligneSalaires)).as("sans régime, l'exercice n'est pas proposé").isEmpty();
        autoriser();
        engager("P-1", ligneSalaires, 80_000_000L, LocalDate.of(2026, 11, 10), true).exigerAcceptee();

        assertThat(imputables.imputable(ligneSalaires)).hasValueSatisfying(l -> {
            assertThat(l.transitoire()).isTrue();
            // Onze douzièmes de 960 M au 30/11, moins 80 M engagés.
            assertThat(l.disponible()).isEqualTo(800_000_000L);
        });
        assertThat(engager("P-2", ligneSalaires, 800_000_001L, null, true).refus().disponible())
                .isEqualTo(800_000_000L);
        assertThat(imputables.rechercher("")).filteredOn(l -> l.id().equals(ligneVaccins)).singleElement()
                .satisfies(l -> assertThat(l.disponible()).isZero());
        assertThat(depenses.decrire(List.of(ligneSalaires)).de(List.of(new ImputationLigne(ligneSalaires, 1L))))
                .singleElement().satisfies(i -> {
                    assertThat(i.disponible()).isEqualTo(800_000_000L);
                    assertThat(i.transitoire()).isTrue();
                });
    }

    @Test
    @DisplayName("À l'ouverture des crédits, les engagements transitoires pèsent déjà sur leurs lignes ; elles ne se suppriment plus")
    void reprise() {
        autoriser();
        engager("P-1", ligneSalaires, 78_000_000L, LocalDate.of(2026, 1, 10), true).exigerAcceptee();
        assertThatThrownBy(() -> lignes.initSupprimer(new ChangerEtatInput(ligneSalaires, "Doublon")))
                .isInstanceOf(ConflitMetierException.class).hasFieldOrPropertyWithValue("code", "LIGNE_DEJA_ENGAGEE");

        em.getEntityManager().createNativeQuery("UPDATE budget_exercice SET etat = 'EXECUTOIRE', "
                + "resolution_ca_reference = r.resolution_ca_reference, resolution_ca_date = r.resolution_ca_date, "
                + "resolution_ca_document_id = r.resolution_ca_document_id, resolution_ca_fichier = r.resolution_ca_fichier, "
                + "decision_executoire_reference = r.decision_executoire_reference, "
                + "decision_executoire_date = r.decision_executoire_date, "
                + "decision_executoire_document_id = r.decision_executoire_document_id, "
                + "decision_executoire_fichier = r.decision_executoire_fichier, "
                + "rendu_executoire_par = r.rendu_executoire_par, rendu_executoire_le = r.rendu_executoire_le "
                + "FROM (SELECT * FROM budget_exercice WHERE annee = 2025) r WHERE budget_exercice.annee = 2026")
                .executeUpdate();
        em.clear();
        execution.ouvrir(new OperationInput("OUV-2026", new PieceOrigine("BUDGET", "DECISION", "D"), null,
                List.of(new Imputation(ligneSalaires, 990_000_000L)))).exigerAcceptee();

        SituationLigne s = execution.situation(ligneSalaires);
        assertThat(s.engage()).isEqualTo(78_000_000L);
        assertThat(s.disponible()).isEqualTo(912_000_000L);
    }

    @Test
    @DisplayName("La fiche donne le plafond du mois et le consommé ; levé, le régime n'autorise plus rien")
    void ficheEtLevee() {
        autoriser();
        engager("P-1", ligneSalaires, 78_000_000L, LocalDate.of(2026, 1, 10), true).exigerAcceptee();

        RegimeTransitoireOutput fiche = regime.consulter(2026);
        assertThat(fiche.enVigueur()).isTrue();
        assertThat(fiche.lignes()).singleElement().satisfies(l -> {
            assertThat(l.creditPrecedent()).isEqualTo(960_000_000L);
            assertThat(l.plafond()).as("onze douzièmes au 30/11").isEqualTo(880_000_000L);
            assertThat(l.consomme()).isEqualTo(78_000_000L);
        });

        assertThat(regime.lever(2026).enVigueur()).isFalse();
        assertThat(engager("P-2", ligneSalaires, 1_000L, null, true).refus().code()).isEqualTo("BUDGET_NON_EXECUTOIRE");
        assertThatThrownBy(() -> regime.lever(2026)).hasFieldOrPropertyWithValue("code", "REGIME_TRANSITOIRE_ABSENT");
    }

    @Test
    @DisplayName("Autorisation refusée : nature de recette, exercice exécutoire, année précédente absente")
    void autorisationsRefusees() {
        assertThatThrownBy(() -> regime.autoriser(new AutoriserRegimeTransitoireInput(2026, "NS-1", null,
                Set.of(jeu.ventesBovins)))).hasFieldOrPropertyWithValue("code", "NATURE_DE_RECETTE");
        assertThatThrownBy(() -> regime.autoriser(new AutoriserRegimeTransitoireInput(2026, "NS-1", null, Set.of())))
                .hasFieldOrPropertyWithValue("code", "NATURES_OBLIGATOIRES");
        assertThatThrownBy(() -> regime.autoriser(new AutoriserRegimeTransitoireInput(2025, "NS-1", null,
                Set.of(salaires)))).hasFieldOrPropertyWithValue("code", "BUDGET_DEJA_EXECUTOIRE");
    }
}
