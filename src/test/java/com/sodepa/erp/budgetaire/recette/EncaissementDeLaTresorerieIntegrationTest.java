package com.sodepa.erp.budgetaire.recette;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.execution.infrastructure.repo.SituationLigneRepository;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.recette.application.EncaissementsDeLaTresorerie;
import com.sodepa.erp.budgetaire.recette.application.inputs.ConstaterEncaissementInput;
import com.sodepa.erp.budgetaire.recette.application.outputs.EncaissementOutput;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.LieuEncaissement;
import com.sodepa.erp.budgetaire.recette.infrastructure.repo.EncaissementRepository;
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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Le port des encaissements, appelé par un autre module : il nomme l'unité et
 * la nature, et le budget écrit dans sa propre transaction. Le jeu doit donc
 * être validé avant l'appel.
 */
@DisplayName("US-BUD-401 — Encaissement signalé par la Trésorerie, sur transactions validées")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class EncaissementDeLaTresorerieIntegrationTest extends BudgetaireIntegrationTest {

    @Autowired private EncaissementsDeLaTresorerie port;
    @Autowired private SituationLigneRepository situations;
    @Autowired private EncaissementRepository encaissements;
    @Autowired private TestEntityManager em;
    @Autowired private PlatformTransactionManager transactions;

    private JeuBudgetaire jeu;
    private UUID ventes;

    @BeforeEach
    void preparer() {
        enTransaction(() -> {
            jeu = JeuBudgetaire.enBase(em);
            UUID exercice = jeu.ajouterExercice(2026, EtatExercice.EXECUTOIRE);
            ventes = jeu.ligneDe(exercice, jeu.structureNdokayo, jeu.suiviSanitaire, jeu.ventesBovins, 120_000_000L);
        });
    }

    @AfterEach
    void nettoyer() {
        enTransaction(() -> jeu.effacer());
    }

    private void enTransaction(Runnable action) {
        new TransactionTemplate(transactions).executeWithoutResult(statut -> action.run());
    }

    private static ConstaterEncaissementInput signalement(String unite, String nature) {
        return new ConstaterEncaissementInput("CAISSE-2026-88", null, unite, null, nature, 4_500_000L,
                LocalDate.of(2026, 10, 15), LieuEncaissement.CAISSE_A, "Q-88", "M. Bello");
    }

    @Test
    @DisplayName("Unité et nature nommées sans accents ni casse : reconnues, imputées")
    void nommees() {
        EncaissementOutput e = port.signaler(signalement("ranch de ndokayo", "VENTES DE BOVINS"));

        assertThat(e.etat()).isEqualTo(EtatEncaissement.IMPUTE);
        assertThat(e.ligneId()).isEqualTo(ventes);
        assertThat(situations.findById(ventes).orElseThrow().getRealise()).isEqualTo(4_500_000L);
    }

    @Test
    @DisplayName("Unité inconnue : l'encaissement attend, avec le nom que la caisse a donné")
    void uniteInconnue() {
        EncaissementOutput e = port.signaler(signalement("Ranch de Mbandjock", "Ventes de bovins"));

        assertThat(e.etat()).isEqualTo(EtatEncaissement.A_IMPUTER);
        assertThat(e.structure()).isEqualTo("Ranch de Mbandjock");
        assertThat(e.motifAttente()).contains("Ranch de Mbandjock");
    }

    @Test
    @DisplayName("Deux envois simultanés de la même quittance : une seule recette")
    void memeCleEnMemeTemps() throws Exception {
        Callable<UUID> envoi = () -> port.signaler(signalement("IT_NDOKAYO", "IT-7011")).id();
        try (ExecutorService fils = Executors.newFixedThreadPool(2)) {
            List<Future<UUID>> envois = fils.invokeAll(List.of(envoi, envoi), 30, TimeUnit.SECONDS);
            assertThat(envois.get(0).get()).isEqualTo(envois.get(1).get());
        }
        assertThat(encaissements.count()).isEqualTo(1);
        assertThat(situations.findById(ventes).orElseThrow().getRealise()).isEqualTo(4_500_000L);
    }
}
