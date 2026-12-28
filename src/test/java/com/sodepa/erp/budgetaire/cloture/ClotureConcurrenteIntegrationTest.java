package com.sodepa.erp.budgetaire.cloture;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.application.outputs.ResultatOperation;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * La clôture relit les restes sous le verrou de l'exercice : une dépense
 * lancée au même moment attend sa fin, puis est refusée. Le verrou ne
 * s'éprouve qu'entre transactions validées.
 */
@DisplayName("US-BUD-407 — Clôture et dépense au même moment, sur transactions validées")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ClotureConcurrenteIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private ClotureAdapter clotures;
    @Autowired private ExecutionBudgetaire execution;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID vaccins;

    @BeforeEach
    void preparer() {
        enTransaction(() -> {
            jeu = JeuBudgetaire.enBase(em);
            UUID exercice = jeu.ajouterExercice(2025, EtatExercice.EXECUTOIRE);
            vaccins = jeu.ligneDe(exercice, jeu.structureNdokayo, jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        });
        execution.ouvrir(new OperationInput("ouverture-2025", new PieceOrigine("BUDGET", "DECISION_EXECUTOIRE", "DE-2025"),
                LocalDate.of(2025, 1, 1), List.of(new Imputation(vaccins, 10_000_000L)))).exigerAcceptee();
        connecte(CHEF_BUDGET);
        clotures.demanderCloture(2025);
        connecte(VALIDATEUR);
    }

    @AfterEach
    void nettoyer() {
        enTransaction(() -> jeu.effacer());
    }

    private void enTransaction(Runnable action) {
        new TransactionTemplate(transactions).executeWithoutResult(statut -> action.run());
    }

    @Test
    @DisplayName("Engagement lancé pendant la validation : il attend, puis l'exercice clos le refuse")
    void engagementPendantLaCloture() throws Exception {
        try (ExecutorService fil = Executors.newSingleThreadExecutor()) {
            AtomicReference<Future<ResultatOperation>> depense = new AtomicReference<>();
            enTransaction(() -> {
                clotures.validerCloture(2025);
                depense.set(fil.submit(() -> execution.engager(new EngagementInput("BE-IT", new PieceOrigine("BUDGET",
                        "BE", "BE-IT"), null, null, List.of(new Imputation(vaccins, 1_000_000L))))));
                assertThatThrownBy(() -> depense.get().get(1, TimeUnit.SECONDS)).as("en attente du verrou")
                        .isInstanceOf(TimeoutException.class);
            });

            assertThat(depense.get().get(20, TimeUnit.SECONDS).acceptee()).isFalse();
        }
        assertThat(execution.situation(vaccins).engage()).isZero();
        assertThat(clotures.etatCloture(2025).etat()).isEqualTo(EtatExercice.CLOS);
    }
}
