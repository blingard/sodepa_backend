package com.sodepa.erp.budgetaire.execution;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.CorrectionInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.LiberationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.LigneApresOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation.Statut;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.Compteur;
import com.sodepa.erp.budgetaire.execution.infrastructure.entities.TypeMouvement;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-113 sur une base réelle : montants issus des mouvements, opérations
 * simultanées, rejeu, immuabilité.
 *
 * <p>
 * Le budget écrit dans sa propre transaction : il ne verrait pas un jeu de
 * données resté dans la transaction annulée d'un test ordinaire, et la
 * concurrence ne s'éprouve qu'entre transactions validées. Ces tests tournent
 * donc hors transaction ; le jeu est validé avant chaque test et effacé après.
 * </p>
 */
@DisplayName("US-BUD-113 — journal des mouvements et disponible sur PostgreSQL")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ExecutionBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    private static final long DIX_MILLIONS = 10_000_000L;

    @Autowired private ExecutionBudgetaire execution;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;
    private UUID suivi;

    @BeforeEach
    void preparer() {
        jeu = enTransaction(() -> JeuBudgetaire.enBase(em));
        vaccins = enTransaction(() -> jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, DIX_MILLIONS));
        suivi = enTransaction(() -> jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_500_000L));
        enTransaction(() -> {
            jeu.exerciceA(EtatExercice.EXECUTOIRE);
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

    private static PieceOrigine piece(String type, String reference) {
        return new PieceOrigine("ACHATS", type, reference);
    }

    private ResultatOperation ouvrir(UUID ligne, long montant) {
        return execution.ouvrir(new OperationInput("ouverture-" + ligne, new PieceOrigine("BUDGET",
                "DECISION_EXECUTOIRE", "DE-2027"), null, List.of(new Imputation(ligne, montant))));
    }

    private ResultatOperation viser(String cle, UUID ligne, long montant) {
        return execution.mettreDeCote(new OperationInput(cle, piece("DEMANDE_ACQUISITION", cle), null,
                List.of(new Imputation(ligne, montant))));
    }

    /** Chaque compteur de la situation vaut la somme des mouvements de son type. */
    private void verifierInvariant(UUID ligne) {
        Map<Compteur, Long> sommes = new EnumMap<>(Compteur.class);
        for (Compteur c : Compteur.values()) {
            sommes.put(c, 0L);
        }
        List<?> lignes = enTransaction(() -> em.getEntityManager().createNativeQuery(
                        "SELECT type, SUM(montant) FROM budget_mouvement WHERE ligne_id = :ligne GROUP BY type")
                .setParameter("ligne", ligne).getResultList());
        for (Object o : lignes) {
            Object[] r = (Object[]) o;
            sommes.merge(TypeMouvement.valueOf((String) r[0]).compteur(), ((Number) r[1]).longValue(), Long::sum);
        }
        SituationLigne s = execution.situation(ligne);
        assertThat(s.creditOuvert()).as("crédit ouvert").isEqualTo(sommes.get(Compteur.CREDIT_OUVERT));
        assertThat(s.misDeCote()).as("mis de côté").isEqualTo(sommes.get(Compteur.MIS_DE_COTE));
        assertThat(s.engage()).as("engagé").isEqualTo(sommes.get(Compteur.ENGAGE));
        assertThat(s.liquide()).as("liquidé").isEqualTo(sommes.get(Compteur.LIQUIDE));
        assertThat(s.paye()).as("payé").isEqualTo(sommes.get(Compteur.PAYE));
    }

    private long nombreDeMouvements() {
        return enTransaction(() -> ((Number) em.getEntityManager()
                .createNativeQuery("SELECT COUNT(*) FROM budget_mouvement").getSingleResult()).longValue());
    }

    @Test
    @DisplayName("Une opération validée qui franchit 80 % laisse son alerte en base (US-BUD-225)")
    void alerteApresValidation() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        viser("DA-80", vaccins, 9_000_000L).exigerAcceptee();
        assertThat(alertesDe(vaccins)).as("une mise de côté n'est pas une consommation").isZero();
        execution.engager(new EngagementInput("BE-80", piece("BE", "BE-80"), null, "DA-80",
                List.of(new Imputation(vaccins, 8_500_000L)))).exigerAcceptee();
        assertThat(alertesDe(vaccins)).isEqualTo(1L);
    }

    private long alertesDe(UUID ligne) {
        return enTransaction(() -> ((Number) em.getEntityManager().createNativeQuery(
                "SELECT count(*) FROM budget_alerte WHERE ligne_id = :ligne").setParameter("ligne", ligne)
                .getSingleResult()).longValue());
    }

    @Test
    @DisplayName("Montants issus des mouvements : ouverture 10 M, visa 2,4 M, engagement 2,3 M → mis de côté 0, engagé 2,3 M, disponible 7,7 M")
    void montantsIssusDesMouvements() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        viser("DA-2027-0042", vaccins, 2_400_000L).exigerAcceptee();
        assertThat(execution.situation(vaccins).disponible()).isEqualTo(7_600_000L);

        ResultatOperation engagement = execution.engager(new EngagementInput("BE-2027-NDK-0007",
                piece("BON_ENGAGEMENT", "BE-2027-NDK-0007"), null, "DA-2027-0042",
                List.of(new Imputation(vaccins, 2_300_000L))));

        assertThat(engagement.statut()).isEqualTo(Statut.ACCEPTEE);
        assertThat(engagement.lignes()).containsExactly(new LigneApresOperation(vaccins, 7_700_000L));
        SituationLigne s = execution.situation(vaccins);
        assertThat(s.creditInitial()).isEqualTo(DIX_MILLIONS);
        assertThat(s.creditOuvert()).isEqualTo(DIX_MILLIONS);
        assertThat(s.misDeCote()).isZero();
        assertThat(s.engage()).isEqualTo(2_300_000L);
        assertThat(s.disponible()).isEqualTo(7_700_000L);
        verifierInvariant(vaccins);
        // Ouverture, mise de côté, puis libération du reliquat du visa et engagement.
        assertThat(nombreDeMouvements()).isEqualTo(4);
    }

    @Test
    @DisplayName("Opérations simultanées : dix visas de 600 000 sur 1 000 000 → un accepté, neuf refusés en 409 avec le disponible, 400 000 restants")
    void operationsSimultanees() throws Exception {
        ouvrir(vaccins, 1_000_000L).exigerAcceptee();

        int nombre = 10;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<ResultatOperation>> appels = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            String cle = "DA-2027-01" + String.format("%02d", i);
            appels.add(pool.submit(() -> {
                depart.await();
                return viser(cle, vaccins, 600_000L);
            }));
        }
        depart.countDown();
        List<ResultatOperation> resultats = new ArrayList<>();
        for (Future<ResultatOperation> appel : appels) {
            resultats.add(appel.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();

        assertThat(resultats).filteredOn(ResultatOperation::acceptee).hasSize(1);
        List<ResultatOperation> refus = resultats.stream().filter(r -> !r.acceptee()).toList();
        assertThat(refus).hasSize(9).allSatisfy(r -> {
            assertThat(r.refus().code()).isEqualTo("CREDIT_INSUFFISANT");
            assertThat(r.refus().disponible()).isEqualTo(400_000L);
            assertThat(r.refus().montantDemande()).isEqualTo(600_000L);
            assertThatThrownBy(r::exigerAcceptee)
                    .isInstanceOf(ConflitMetierException.class)
                    .hasFieldOrPropertyWithValue("status", HttpStatus.CONFLICT)
                    .satisfies(e -> assertThat(((ApiException) e).getDetails())
                            .containsEntry("disponible", 400_000L).containsEntry("ligneId", vaccins));
        });
        assertThat(execution.situation(vaccins).disponible()).isEqualTo(400_000L);
        assertThat(nombreDeMouvements()).isEqualTo(2);
        verifierInvariant(vaccins);
    }

    @Test
    @DisplayName("BE sur deux lignes pris dans des ordres opposés, en parallèle : aucun interblocage, tout est engagé")
    void pasDInterblocage() throws Exception {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        ouvrir(suivi, 2_500_000L).exigerAcceptee();

        int nombre = 10;
        ExecutorService pool = Executors.newFixedThreadPool(nombre);
        CountDownLatch depart = new CountDownLatch(1);
        List<Future<ResultatOperation>> appels = new ArrayList<>();
        for (int i = 0; i < nombre; i++) {
            String cle = "BE-2027-NDK-01" + String.format("%02d", i);
            List<Imputation> imputations = i % 2 == 0
                    ? List.of(new Imputation(vaccins, 10_000L), new Imputation(suivi, 10_000L))
                    : List.of(new Imputation(suivi, 10_000L), new Imputation(vaccins, 10_000L));
            appels.add(pool.submit(() -> {
                depart.await();
                return execution.engager(new EngagementInput(cle, piece("BON_ENGAGEMENT", cle), null, null,
                        imputations));
            }));
        }
        depart.countDown();
        for (Future<ResultatOperation> appel : appels) {
            assertThat(appel.get(60, TimeUnit.SECONDS).statut()).isEqualTo(Statut.ACCEPTEE);
        }
        pool.shutdown();

        assertThat(execution.situation(vaccins).engage()).isEqualTo(100_000L);
        assertThat(execution.situation(suivi).engage()).isEqualTo(100_000L);
        verifierInvariant(vaccins);
        verifierInvariant(suivi);
    }

    @Test
    @DisplayName("Rejeu : la même mise de côté pour DA-2027-0042 ne crée aucun mouvement et rend le résultat initial")
    void rejeu() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        ResultatOperation initial = viser("DA-2027-0042", vaccins, 2_400_000L);
        viser("DA-2027-0043", vaccins, 1_000_000L).exigerAcceptee();
        long mouvements = nombreDeMouvements();

        ResultatOperation rejoue = viser("DA-2027-0042", vaccins, 2_400_000L);

        assertThat(rejoue.statut()).isEqualTo(Statut.REJOUEE);
        assertThat(rejoue.operationId()).isEqualTo(initial.operationId());
        assertThat(rejoue.lignes()).isEqualTo(initial.lignes())
                .containsExactly(new LigneApresOperation(vaccins, 7_600_000L));
        assertThat(nombreDeMouvements()).isEqualTo(mouvements);
        assertThat(execution.situation(vaccins).misDeCote()).isEqualTo(3_400_000L);

        assertThatThrownBy(() -> viser("DA-2027-0042", vaccins, 2_500_000L))
                .isInstanceOf(ConflitMetierException.class)
                .hasFieldOrPropertyWithValue("code", "CLE_DEJA_UTILISEE");
    }

    @Test
    @DisplayName("Immuabilité : la base refuse de modifier ou supprimer un mouvement ; une correction est un mouvement inverse")
    void immuabilite() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        viser("DA-2027-0042", vaccins, 2_400_000L).exigerAcceptee();

        for (String sql : List.of("UPDATE budget_mouvement SET montant = 1", "DELETE FROM budget_mouvement",
                "UPDATE budget_operation SET reference_piece = 'X'", "DELETE FROM budget_operation")) {
            assertThatThrownBy(() -> enTransaction(() ->
                    em.getEntityManager().createNativeQuery(sql).executeUpdate()))
                    .as(sql).hasStackTraceContaining("immuable");
        }

        ResultatOperation correction = execution.corriger(new CorrectionInput("CORR-DA-2027-0042",
                new PieceOrigine("BUDGET", "NOTE_CORRECTION", "NC-2027-001"), null, "DA-2027-0042",
                "Visa porté sur la mauvaise ligne"));

        assertThat(correction.statut()).isEqualTo(Statut.ACCEPTEE);
        assertThat(execution.situation(vaccins).misDeCote()).isZero();
        assertThat(nombreDeMouvements()).as("l'erreur et sa correction restent visibles").isEqualTo(3);
        verifierInvariant(vaccins);
        assertThat(execution.corriger(new CorrectionInput("CORR-DA-2027-0042-BIS",
                new PieceOrigine("BUDGET", "NOTE_CORRECTION", "NC-2027-002"), null, "DA-2027-0042", "Encore"))
                .refus().code()).isEqualTo("OPERATION_DEJA_CORRIGEE");
    }

    @Test
    @DisplayName("BE sur deux lignes dont une insuffisante : refusé en entier, rien n'est écrit sur l'autre")
    void engagementMultiLigneAtomique() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        ouvrir(suivi, 2_500_000L).exigerAcceptee();
        long mouvements = nombreDeMouvements();

        ResultatOperation refus = execution.engager(new EngagementInput("BE-2027-NDK-0008",
                piece("BON_ENGAGEMENT", "BE-2027-NDK-0008"), null, null,
                List.of(new Imputation(vaccins, 1_000_000L), new Imputation(suivi, 3_000_000L))));

        assertThat(refus.statut()).isEqualTo(Statut.REFUSEE);
        assertThat(refus.refus().code()).isEqualTo("CREDIT_INSUFFISANT");
        assertThat(refus.refus().ligneId()).isEqualTo(suivi);
        assertThat(refus.refus().disponible()).isEqualTo(2_500_000L);
        // Séparateur des milliers : espace fine insécable en français.
        assertThat(refus.refus().message()).contains("IT-P01-A01-02");
        assertThat(refus.refus().message().replaceAll("[\\s\\u00a0\\u202f]", "")).contains("disponible2500000FCFA");
        assertThat(execution.situation(vaccins).engage()).isZero();
        assertThat(nombreDeMouvements()).isEqualTo(mouvements);
    }

    @Test
    @DisplayName("Libération et désengagement partiel ; on ne désengage pas plus que l'engagé")
    void liberationEtDesengagement() {
        ouvrir(vaccins, DIX_MILLIONS).exigerAcceptee();
        viser("DA-2027-0050", vaccins, 1_000_000L).exigerAcceptee();
        execution.liberer(new LiberationInput("LIB-DA-2027-0050", piece("DEMANDE_ACQUISITION", "DA-2027-0050"), null,
                "DA-2027-0050")).exigerAcceptee();
        assertThat(execution.situation(vaccins).misDeCote()).isZero();
        assertThat(execution.liberer(new LiberationInput("LIB-DA-2027-0050-BIS",
                piece("DEMANDE_ACQUISITION", "DA-2027-0050"), null, "DA-2027-0050")).refus().code())
                .isEqualTo("VISA_SOLDE");

        execution.engager(new EngagementInput("BE-2027-NDK-0009", piece("BON_ENGAGEMENT", "BE-2027-NDK-0009"), null,
                null, List.of(new Imputation(vaccins, 3_000_000L)))).exigerAcceptee();
        execution.desengager(new DesengagementInput("ANN-BE-2027-NDK-0009", piece("BON_COMMANDE", "BC-2027-0031"),
                null, "BE-2027-NDK-0009", List.of(new Imputation(vaccins, 1_000_000L)))).exigerAcceptee();
        assertThat(execution.situation(vaccins).engage()).isEqualTo(2_000_000L);

        assertThat(execution.desengager(new DesengagementInput("ANN-BE-2027-NDK-0009-BIS",
                piece("BON_COMMANDE", "BC-2027-0031"), null, "BE-2027-NDK-0009",
                List.of(new Imputation(vaccins, 2_500_000L)))).refus().code()).isEqualTo("DESENGAGEMENT_EXCESSIF");
        assertThat(execution.situation(vaccins).disponible()).isEqualTo(8_000_000L);
        verifierInvariant(vaccins);
    }

    @Test
    @DisplayName("Budget approuvé mais pas exécutoire : « Le budget 2027 n'est pas encore exécutoire »")
    void budgetNonExecutoire() {
        enTransaction(() -> {
            jeu.exerciceA(EtatExercice.APPROUVE_CA);
            return null;
        });

        ResultatOperation refus = viser("DA-2027-0060", vaccins, 100_000L);

        assertThat(refus.refus().code()).isEqualTo("BUDGET_NON_EXECUTOIRE");
        assertThat(refus.refus().message()).isEqualTo("Le budget 2027 n'est pas encore exécutoire.");
    }
}
