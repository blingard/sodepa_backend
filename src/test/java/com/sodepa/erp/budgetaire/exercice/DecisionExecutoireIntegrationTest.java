package com.sodepa.erp.budgetaire.exercice;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.exercice.application.inputs.RendreExecutoireInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.BudgetExecutoireOutput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.DecisionExecutoireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.share.erreurs.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-103 sur une base réelle : l'exercice devient exécutoire et le
 * journal (US-BUD-113) reçoit l'ouverture de chaque ligne, datée de la
 * décision ; un visa refusé avant, accepté après ; les garde-fous du
 * changelog 54.0.
 *
 * <p>
 * Le visa s'écrit dans sa propre transaction (US-BUD-113) : comme
 * {@code ExecutionBudgetaireIntegrationTest}, ces tests tournent hors
 * transaction, le jeu est validé avant chaque test et effacé après.
 * </p>
 *
 * <p>
 * L'horloge des tests est au 30/11/2026 et la résolution du jeu date du
 * 15/11/2026 : la décision de la story, du 17/12/2026, serait future ; on la
 * date du 27/11/2026.
 * </p>
 */
@DisplayName("US-BUD-103 — décision exécutoire sur PostgreSQL")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DecisionExecutoireIntegrationTest extends BudgetaireIntegrationTest {

    private static final LocalDate DATE_DECISION = LocalDate.of(2026, 11, 27);
    private static final byte[] PDF = "%PDF-1.7\nDécision DG-2026-087 signée".getBytes(StandardCharsets.UTF_8);
    private static final long DIX_MILLIONS = 10_000_000L;

    @Autowired private DecisionExecutoireAdapter adapter;
    @Autowired private ExerciceBudgetaireAdapter exercices;
    @Autowired private ExecutionBudgetaire execution;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;
    private UUID suivi;
    private UUID ventes;

    @BeforeEach
    void preparer() {
        jeu = enTransaction(() -> JeuBudgetaire.enBase(em));
        vaccins = enTransaction(() -> jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, DIX_MILLIONS));
        suivi = enTransaction(() -> jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 0L));
        ventes = enTransaction(() -> jeu.ligne(jeu.achatVaccins, jeu.ventesBovins, 30_000_000L));
        enTransaction(() -> {
            jeu.exerciceA(EtatExercice.APPROUVE_CA);
            return null;
        });
    }

    @AfterEach
    void nettoyer() {
        enTransaction(() -> {
            jeu.effacer();
            return null;
        });
    }

    private <T> T enTransaction(Supplier<T> action) {
        return new TransactionTemplate(transactions).execute(statut -> action.get());
    }

    private BudgetExecutoireOutput decider() {
        connecte(VALIDATEUR);
        return adapter.rendreExecutoire(new RendreExecutoireInput(2027, "DG-2026-087", DATE_DECISION,
                new MockMultipartFile("document", "DG-2026-087.pdf", "application/pdf", PDF)));
    }

    private ResultatOperation viser(String cle) {
        connecte(CHEF_BUDGET);
        return execution.mettreDeCote(new OperationInput(cle, new PieceOrigine("ACHATS", "DEMANDE_ACQUISITION", cle),
                null, List.of(new Imputation(vaccins, 1_000_000L))));
    }

    private List<?> requete(String sql) {
        return enTransaction(() -> em.getEntityManager().createNativeQuery(sql)
                .setParameter("exercice", jeu.exercice2027).getResultList());
    }

    private static void assertCode(Throwable e, String code) {
        assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    @Test
    @DisplayName("Scénario 1 : exercice exécutoire, décision archivée, chaque ligne à crédit ouverte au 27/11/2026")
    void decisionExecutoire() {
        BudgetExecutoireOutput resultat = decider();

        assertThat(resultat.lignesOuvertes()).isEqualTo(2);
        assertThat(resultat.creditOuvert()).isEqualTo(40_000_000L);
        ExerciceBudgetaireOutput exercice = exercices.consulter(2027);
        assertThat(exercice.etat()).isEqualTo(EtatExercice.EXECUTOIRE);
        assertThat(exercice.decisionExecutoire().reference()).isEqualTo("DG-2026-087");
        assertThat(exercice.decisionExecutoire().date()).isEqualTo(DATE_DECISION);
        assertThat(exercice.decisionExecutoire().enregistreePar()).isEqualTo(VALIDATEUR);
        assertThat(exercice.resolutionCa().reference()).as("la résolution reste").isEqualTo("RES-CA-2026-12");

        assertThat(requete("SELECT categorie_documentaire, nom_fichier FROM ged_documents"
                + " WHERE entite_id = :exercice AND id = (SELECT decision_executoire_document_id FROM budget_exercice"
                + " WHERE id = :exercice)"))
                .singleElement().satisfies(r -> assertThat((Object[]) r).containsExactly("DECISION_EXECUTOIRE",
                        "DG-2026-087.pdf"));

        List<?> operations = requete("SELECT o.type, o.module_origine, o.type_piece, o.reference_piece, o.date_operation"
                + " FROM budget_operation o WHERE o.exercice_id = :exercice");
        assertThat(operations).singleElement().satisfies(r -> assertThat((Object[]) r).containsExactly(
                "OUVERTURE", "BUDGET", "DECISION_EXECUTOIRE", "DG-2026-087", DATE_DECISION));
        assertThat(requete("SELECT x.operation_ouverture_id = o.id FROM budget_exercice x, budget_operation o"
                + " WHERE x.id = :exercice AND o.exercice_id = :exercice")).singleElement().isEqualTo(true);

        assertThat(execution.situation(vaccins).creditOuvert()).isEqualTo(DIX_MILLIONS);
        assertThat(execution.situation(ventes).creditOuvert()).as("ligne de recettes").isEqualTo(30_000_000L);
        assertThat(execution.situation(suivi).creditOuvert()).as("crédit nul : pas de mouvement").isZero();
        assertThat(requete("SELECT COUNT(*) FROM budget_mouvement m JOIN budget_operation o ON o.id = m.operation_id"
                + " WHERE o.exercice_id = :exercice")).singleElement()
                .satisfies(n -> assertThat(((Number) n).longValue()).isEqualTo(2));
    }

    @Test
    @DisplayName("Scénario 2 : une seconde décision sur 2027 est refusée, le journal ne bouge pas")
    void uneSeuleDecision() {
        decider();

        assertThatThrownBy(this::decider).satisfies(e -> assertCode(e, "BUDGET_DEJA_EXECUTOIRE"));
        assertThat(requete("SELECT COUNT(*) FROM budget_operation WHERE exercice_id = :exercice")).singleElement()
                .satisfies(n -> assertThat(((Number) n).longValue()).isEqualTo(1));
    }

    @Test
    @DisplayName("Scénario 3 : avant la décision, le visa est refusé (« pas encore exécutoire ») ; après, il passe")
    void pasDeVisaAvantLaDecision() {
        ResultatOperation avant = viser("DA-2027-0001");
        assertThat(avant.acceptee()).isFalse();
        assertThat(avant.refus().code()).isEqualTo("BUDGET_NON_EXECUTOIRE");
        assertThat(avant.refus().message()).isEqualTo("Le budget 2027 n'est pas encore exécutoire.");

        decider();

        assertThat(viser("DA-2027-0002").acceptee()).isTrue();
        assertThat(execution.situation(vaccins).disponible()).isEqualTo(9_000_000L);
    }

    @Test
    @DisplayName("Nature désactivée après l'approbation : refusé, l'exercice reste approuvé, rien n'est archivé")
    void dimensionDesactivee() {
        enTransaction(() -> em.getEntityManager().createNativeQuery("UPDATE budget_nature SET actif = false WHERE id = :id")
                .setParameter("id", jeu.ventesBovins).executeUpdate());

        assertThatThrownBy(this::decider).satisfies(e -> {
            assertCode(e, "DIMENSIONS_INACTIVES");
            assertThat(((ApiException) e).getDetails()).containsEntry("nombreLignes", 1);
        });
        assertThat(exercices.consulter(2027).etat()).isEqualTo(EtatExercice.APPROUVE_CA);
        assertThat(requete("SELECT COUNT(*) FROM ged_documents WHERE entite_id = :exercice"
                + " AND categorie_documentaire = 'DECISION_EXECUTOIRE'")).singleElement()
                .satisfies(n -> assertThat(((Number) n).longValue()).isZero());
    }

    @Test
    @DisplayName("La base exige la décision d'un exercice exécutoire (ck_budget_exercice_decision_executoire)")
    void decisionExigeeParLaBase() {
        assertThatThrownBy(() -> requete("UPDATE budget_exercice SET etat = 'EXECUTOIRE' WHERE id = :exercice"
                + " RETURNING id"))
                .hasStackTraceContaining("ck_budget_exercice_decision_executoire");
    }
}
