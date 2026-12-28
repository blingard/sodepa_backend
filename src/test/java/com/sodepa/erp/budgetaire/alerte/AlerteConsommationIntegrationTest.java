package com.sodepa.erp.budgetaire.alerte;

import com.sodepa.erp.budgetaire.alerte.infrastructure.adapter.AlerteConsommation;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.execution.application.OperationEnregistree;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** US-BUD-225 : prévenir à 80 % puis à 100 %, une fois par seuil, sur PostgreSQL. */
@DisplayName("US-BUD-225 — alertes de consommation")
class AlerteConsommationIntegrationTest extends AvecEngagements {

    @Autowired private AlerteConsommation alertes;
    @Autowired private MoteurExecution moteur;

    private String chefBudget;

    @BeforeEach
    void chefDuBudget() {
        chefBudget = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_BUDGET", jeu.ndokayo), "Chef", "Budget");
        connecteEnUnite(csafc);
    }

    private void engager(String cle, long montant) {
        moteur.executer(DemandeOperation.engagement(new EngagementInput(cle, new PieceOrigine("TEST", "TEST", cle), null,
                null, ImputationLigne.pourLeJournal(sur(vaccins, montant))))).exigerAcceptee();
        // L'écoute attend la validation : le test, annulé, contrôle lui-même la dernière opération.
        alertes.controler(evenements.stream(OperationEnregistree.class).toList().getLast());
    }

    private List<String> recues(String compte) {
        return messagesPour(compte).stream().filter(m -> m.titre().equals("Consommation du crédit"))
                .map(m -> compact(m.message())).toList();
    }

    @Test
    @DisplayName("7 900 000 engagés sur 10 000 000, puis 200 000 : « à 81 % » au CSAFC et au chef du budget, une seule fois")
    void seuilDe80() {
        engager("A", 7_900_000L);
        assertThat(recues(csafc)).isEmpty();

        engager("B", 200_000L);
        engager("C", 100_000L);

        assertThat(List.of(csafc, chefBudget)).allSatisfy(compte -> assertThat(recues(compte)).singleElement()
                .satisfies(m -> assertThat(m).contains("Produitsvétérinaires—RanchdeNdokayo", "à81%", "1900000FCFA")));

        engager("D", 1_800_000L);
        assertThat(recues(csafc)).hasSize(2).last().satisfies(m -> assertThat(m).contains("à100%"));
    }

    @Test
    @DisplayName("Les deux seuils franchis d'un coup : un seul message")
    void deuxSeuilsDUnCoup() {
        engager("A", 10_000_000L);
        assertThat(recues(csafc)).singleElement().satisfies(m -> assertThat(m).contains("à100%"));
    }
}
