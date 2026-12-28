package com.sodepa.erp.budgetaire.depense;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.JeuBudgetaire;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.execution.application.ExecutionBudgetaire;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.Permissions;
import org.assertj.core.api.ThrowingConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Socle des tests de dépenses : budget 2027 du ranch de Ndokayo exécutoire,
 * crédits ouverts, et les acteurs de la procédure.
 *
 * <p>
 * Le moteur rejoint la transaction du budget : ces tests tournent dans la
 * transaction annulée de chaque test, sans rien laisser en base. Les messages
 * ne partent qu'après validation ; on contrôle donc leur publication.
 * </p>
 */
@RecordApplicationEvents
public abstract class DepenseIntegrationTest extends BudgetaireIntegrationTest {

    protected static final String AGENT_SB = "33333333-3333-3333-3333-333333333331";
    protected static final String SDFBM = "33333333-3333-3333-3333-333333333332";
    protected static final String DAF = "33333333-3333-3333-3333-333333333333";
    protected static final String DG = "33333333-3333-3333-3333-333333333334";

    @Autowired protected TestEntityManager em;
    @Autowired protected ExecutionBudgetaire execution;
    @Autowired protected ApplicationEvents evenements;

    protected JeuBudgetaire jeu;
    /** « Ranch de Ndokayo × achat des vaccins », 10 000 000 ouverts. */
    protected UUID vaccins;
    /** « Ranch de Ndokayo × suivi sanitaire », 2 500 000 ouverts. */
    protected UUID suivi;
    /** Compte du CSAFC du ranch, qui vise et engage pour l'unité. */
    protected String csafc;
    /** Compte du directeur du ranch, son ordonnateur. */
    protected String directeur;

    @BeforeEach
    void ouvrirLeBudget() {
        jeu = JeuBudgetaire.enBase(em);
        vaccins = jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        suivi = jeu.ligne(jeu.suiviSanitaire, jeu.produitsVeterinaires, 2_500_000L);
        directeur = jeu.titulaire(jeu.duo, "Oumarou", "Directeur");
        csafc = jeu.titulaire(jeu.ajouterPoste("IT_POSTE_CSAFC", jeu.serviceEngagement), "Awa", "Csafc");
        jeu.exerciceA(EtatExercice.EXECUTOIRE);
        ouvrir(vaccins, 10_000_000L);
        ouvrir(suivi, 2_500_000L);
    }

    protected void ouvrir(UUID ligne, long montant) {
        execution.ouvrir(new OperationInput("ouverture-" + ligne, new PieceOrigine("BUDGET", "DECISION_EXECUTOIRE",
                "DG-2026-087"), null, List.of(new Imputation(ligne, montant)))).exigerAcceptee();
    }

    /** Seul ce titulaire détient l'habilitation, quand un adaptateur demande qui peut agir. */
    protected void pouvoir(Permissions permission, Supplier<String> titulaire) {
        when(utilsService.detientUnePermission(permission)).thenAnswer(i -> connecte().equals(titulaire.get()));
    }

    /** Montants relus en base : les compteurs s'écrivent hors du contexte de persistance. */
    protected SituationLigne situation(UUID ligne) {
        em.flush();
        em.clear();
        return execution.situation(ligne);
    }

    protected static MockMultipartFile pdf(String nom) {
        return new MockMultipartFile("document", nom + ".pdf", "application/pdf",
                ("%PDF-1.7 " + nom).getBytes(StandardCharsets.UTF_8));
    }

    protected static List<ImputationLigne> sur(UUID ligne, long montant) {
        return List.of(new ImputationLigne(ligne, montant));
    }

    protected static ThrowingConsumer<Throwable> refus(String code) {
        return e -> assertThat(e).isInstanceOf(ApiException.class).hasFieldOrPropertyWithValue("code", code);
    }

    protected List<MessageBudget> messagesPour(String compte) {
        return evenements.stream(MessageBudget.class).filter(m -> m.comptes().contains(UUID.fromString(compte)))
                .toList();
    }

    /** Message sans espaces : les milliers sont séparés par une espace fine insécable. */
    protected static String compact(String message) {
        return message.replaceAll("[\\s\\u00a0\\u202f]", "");
    }
}
