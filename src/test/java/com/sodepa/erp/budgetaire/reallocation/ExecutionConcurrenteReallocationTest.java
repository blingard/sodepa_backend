package com.sodepa.erp.budgetaire.reallocation;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.DesengagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.reallocation.application.DegreUrgence;
import com.sodepa.erp.budgetaire.reallocation.application.EtatReallocation;
import com.sodepa.erp.budgetaire.reallocation.application.NiveauReallocation;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.adapter.ExecutionReallocationAdapter;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.entities.ReallocationEntity;
import com.sodepa.erp.budgetaire.reallocation.infrastructure.repo.ReallocationRepository;
import com.sodepa.erp.share.erreurs.ConflitMetierException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * L'exécution entre transactions validées : le refus du budget laisse la
 * demande « à revoir » malgré le 409, et deux exécutions simultanées ne
 * déplacent le crédit qu'une fois.
 */
@DisplayName("US-BUD-307 — exécution refusée ou simultanée, sur transactions validées")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ExecutionConcurrenteReallocationTest extends BudgetaireIntegrationTest {

    private static final String AGENT = "44444444-4444-4444-4444-444444444443";

    @Autowired private ExecutionBudgetaire execution;
    @Autowired private ExecutionReallocationAdapter executions;
    @Autowired private ReallocationRepository reallocations;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;
    private UUID suivi;

    @BeforeEach
    void preparer() {
        enTransaction(() -> {
            jeu = JeuBudgetaire.enBase(em);
            vaccins = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
            suivi = jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_500_000L);
            jeu.exerciceA(EtatExercice.EXECUTOIRE);
            return null;
        });
        for (UUID ligne : List.of(vaccins, suivi)) {
            execution.ouvrir(new OperationInput("ouverture-" + ligne, new PieceOrigine("BUDGET", "DECISION_EXECUTOIRE",
                    "DE-2027"), null, List.of(new Imputation(ligne, ligne.equals(vaccins) ? 10_000_000L : 2_500_000L))))
                    .exigerAcceptee();
        }
        connecte(AGENT);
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

    /** Demande décidée, telle que le circuit la laisserait. */
    private UUID decidee(String numero, long montant) {
        UUID id = UUID.randomUUID();
        enTransaction(() -> em.persist(ReallocationEntity.builder().id(id).numero(numero)
                .exerciceId(jeu.exercice2027).ligneSourceId(vaccins).ligneCibleId(suivi)
                .structureSourceId(jeu.structureNdokayo).structureCibleId(jeu.structureNdokayo).montant(montant)
                .objet("Suivi").justification("Besoin").urgence(DegreUrgence.NORMALE).impact("Suivi").risques("Aucun")
                .demandeur(CHEF_BUDGET).demandeLe(MAINTENANT).niveau(NiveauReallocation.NIVEAU_1)
                .seuil(new BigDecimal("5")).dejaRealloue(0L).criteres("").etat(EtatReallocation.A_EXECUTER).cycle(1)
                .decisionNumero("DR-" + numero).decideePar(VALIDATEUR).decideeLe(MAINTENANT).build()));
        return id;
    }

    private EtatReallocation etat(UUID id) {
        return enTransaction(() -> reallocations.findById(id).orElseThrow().getEtat());
    }

    @Test
    @DisplayName("Disponible tombé à 1 000 000 depuis la décision : 409, et la demande revient au Service du Budget")
    void disponibleChange() {
        UUID id = decidee("REA-IT-1", 1_500_000L);
        execution.engager(new EngagementInput("BE-1", new PieceOrigine("BUDGET", "BE", "BE-1"), null, null,
                List.of(new Imputation(vaccins, 9_000_000L)))).exigerAcceptee();

        assertThatThrownBy(() -> executions.executer(id)).isInstanceOf(ConflitMetierException.class)
                .hasFieldOrPropertyWithValue("code", "CREDIT_INSUFFISANT");

        assertThat(etat(id)).isEqualTo(EtatReallocation.A_REVOIR);
        assertThat(execution.situation(vaccins).disponible()).isEqualTo(1_000_000L);
        assertThat(execution.situation(suivi).creditOuvert()).isEqualTo(2_500_000L);

        execution.desengager(new DesengagementInput("BE-1-ANNULE", new PieceOrigine("BUDGET", "BE", "BE-1"), null, "BE-1",
                List.of(new Imputation(vaccins, 9_000_000L)))).exigerAcceptee();
        assertThat(executions.executer(id).reallocation().etat()).as("crédit revenu : le budget réessaie")
                .isEqualTo(EtatReallocation.EXECUTEE);
        assertThat(execution.situation(suivi).creditOuvert()).isEqualTo(4_000_000L);
    }

    @Test
    @DisplayName("Deux exécutions simultanées de la même demande : une seule déplace le crédit")
    void uneSeuleFois() throws Exception {
        UUID id = decidee("REA-IT-2", 1_500_000L);

        List<Throwable> echecs = simultanement(() -> executions.executer(id), () -> executions.executer(id));

        assertThat(echecs).singleElement()
                .satisfies(e -> assertThat(e).hasFieldOrPropertyWithValue("code", "ETAT_REALLOCATION"));
        assertThat(execution.situation(vaccins).creditOuvert()).isEqualTo(8_500_000L);
        assertThat(execution.situation(suivi).creditOuvert()).isEqualTo(4_000_000L);
    }

    @Test
    @DisplayName("Deux demandes du même budget en même temps : deux versions qui se suivent")
    void versionsQuiSeSuivent() throws Exception {
        UUID premiere = decidee("REA-IT-3", 1_000_000L);
        UUID seconde = decidee("REA-IT-4", 500_000L);

        assertThat(simultanement(() -> executions.executer(premiere), () -> executions.executer(seconde))).isEmpty();

        List<?> rangs = enTransaction(() -> em.getEntityManager()
                .createQuery("select v.rang from VersionRectifieeEntity v order by v.rang").getResultList());
        assertThat(rangs).isEqualTo(List.of(1, 2));
        assertThat(execution.situation(vaccins).creditOuvert()).isEqualTo(8_500_000L);
    }

    /** Lance les actions ensemble ; rend les échecs. */
    private static List<Throwable> simultanement(Runnable... actions) throws Exception {
        CountDownLatch depart = new CountDownLatch(1);
        List<Throwable> echecs = new ArrayList<>();
        try (ExecutorService fils = Executors.newFixedThreadPool(actions.length)) {
            List<Future<?>> taches = new ArrayList<>();
            for (Runnable action : actions) {
                taches.add(fils.submit(() -> {
                    depart.await();
                    action.run();
                    return null;
                }));
            }
            depart.countDown();
            for (Future<?> tache : taches) {
                try {
                    tache.get(30, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    echecs.add(e.getCause());
                }
            }
        }
        return echecs;
    }
}
