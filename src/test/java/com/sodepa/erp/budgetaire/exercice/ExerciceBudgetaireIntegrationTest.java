package com.sodepa.erp.budgetaire.exercice;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.exercice.application.inputs.CreerExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.inputs.DeciderDemandeExerciceInput;
import com.sodepa.erp.budgetaire.exercice.application.outputs.ExerciceBudgetaireOutput;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import jakarta.persistence.PersistenceException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-101 sur une base réelle : création par le maker-checker, unicité de
 * l'année. L'horloge des tests est au 30/11/2026 : seul 2027 se prépare.
 */
@DisplayName("US-BUD-101 — exercices budgétaires sur PostgreSQL")
class ExerciceBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private ExerciceBudgetaireAdapter adapter;
    @Autowired private TestEntityManager em;

    private void creerEtValider(int annee) {
        connecte(CHEF_BUDGET);
        var soumission = adapter.initCreer(new CreerExerciceInput(annee));
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeExerciceInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("Création : après validation par un second utilisateur, l'exercice existe en préparation, du 01/01 au 31/12")
    void creation() {
        creerEtValider(2027);

        ExerciceBudgetaireOutput exercice = adapter.consulter(2027);
        assertThat(exercice.etat()).isEqualTo(EtatExercice.EN_PREPARATION);
        assertThat(exercice.dateDebut()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(exercice.dateFin()).isEqualTo(LocalDate.of(2027, 12, 31));
        assertThat(exercice.creePar()).isEqualTo(CHEF_BUDGET);
        assertThat(exercice.validePar()).isEqualTo(VALIDATEUR);
    }

    @Test
    @DisplayName("Exercice en double : doublon certain, refusé sous l'année")
    void doublon() {
        creerEtValider(2027);
        connecte(CHEF_BUDGET);

        assertThatThrownBy(() -> adapter.initCreer(new CreerExerciceInput(2027)))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "DOUBLON_CERTAIN")
                .hasMessageContaining("Année de l'exercice identique à une fiche existante");
    }

    @Test
    @DisplayName("Année en double écrite sans passer par l'application : refusée par uk_budget_exercice_annee")
    void doublonRefuseParLaBase() {
        creerEtValider(2027);

        assertThatThrownBy(() -> em.persistAndFlush(ExerciceBudgetaireEntity.builder().id(UUID.randomUUID())
                .annee(2027).etat(EtatExercice.EN_PREPARATION)
                .dateDebut(LocalDate.of(2027, 1, 1)).dateFin(LocalDate.of(2027, 12, 31))
                .creePar(CHEF_BUDGET).creeLe(MAINTENANT).validePar(VALIDATEUR).valideLe(MAINTENANT).build()))
                .isInstanceOf(PersistenceException.class)
                .hasStackTraceContaining("uk_budget_exercice_annee");
    }
}
