package com.sodepa.erp.budgetaire.parametre;

import com.sodepa.erp.budgetaire.BudgetaireIntegrationTest;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.parametre.application.ParametresEnVigueur;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.parametre.application.inputs.ProgrammerValeurInput;
import com.sodepa.erp.budgetaire.parametre.infrastructure.adapter.ParametreBudgetaireAdapter;
import com.sodepa.erp.budgetaire.parametre.infrastructure.entities.CodeParametre;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * US-BUD-112 sur une base réelle : les valeurs initiales semées par le
 * changelog 37.0, et une nouvelle valeur datée lue à la bonne date par le
 * port {@link ParametresEnVigueur}, celui qu'interroge le module Achats.
 */
@DisplayName("US-BUD-112 — seuils et paramètres datés sur PostgreSQL")
class ParametreBudgetaireIntegrationTest extends BudgetaireIntegrationTest {

    private static final LocalDate VEILLE = LocalDate.of(2027, 2, 28);
    private static final LocalDate DATE_EFFET = LocalDate.of(2027, 3, 1);

    @Autowired private ParametreBudgetaireAdapter adapter;
    @Autowired private ParametresEnVigueur parametres;
    @Autowired private TestEntityManager em;

    private static BigDecimal fcfa(long montant) {
        return BigDecimal.valueOf(montant);
    }

    @Test
    @DisplayName("Valeurs initiales : tranches d'achat, caisse B, avance de mission, réallocation, alertes")
    void valeursInitiales() {
        LocalDate aujourdhui = LocalDate.of(2026, 11, 30);

        assertThat(parametres.valeur(CodeParametre.ACHAT_TROIS_PRO_FORMA, aujourdhui)).isEqualByComparingTo("100000");
        assertThat(parametres.valeur(CodeParametre.ACHAT_BON_COMMANDE, aujourdhui)).isEqualByComparingTo("500000");
        assertThat(parametres.valeur(CodeParametre.ACHAT_LETTRE_COMMANDE, aujourdhui)).isEqualByComparingTo("15000000");
        assertThat(parametres.valeur(CodeParametre.ACHAT_MARCHE, aujourdhui)).isEqualByComparingTo("50000000");
        assertThat(parametres.valeur(CodeParametre.CAISSE_B_PLAFOND_APPROVISIONNEMENT, aujourdhui))
                .isEqualByComparingTo("7500000");
        assertThat(parametres.valeur(CodeParametre.AVANCE_MISSION_TAUX, aujourdhui)).isEqualByComparingTo("65");
        assertThat(parametres.valeur(CodeParametre.REALLOCATION_SEUIL_SIMPLE, aujourdhui)).isEqualByComparingTo("5");
        assertThat(parametres.valeur(CodeParametre.ALERTE_CONSOMMATION_PREMIERE, aujourdhui)).isEqualByComparingTo("80");
        assertThat(parametres.valeur(CodeParametre.ALERTE_CONSOMMATION_SECONDE, aujourdhui)).isEqualByComparingTo("100");

        assertThat(parametres.trancheAchat(fcfa(99_999), aujourdhui)).isEqualTo(TrancheAchat.SANS_COMMANDE);
        assertThat(parametres.trancheAchat(fcfa(100_000), aujourdhui)).isEqualTo(TrancheAchat.TROIS_PRO_FORMA);
        assertThat(parametres.trancheAchat(fcfa(499_999), aujourdhui)).isEqualTo(TrancheAchat.TROIS_PRO_FORMA);
        assertThat(parametres.trancheAchat(fcfa(500_000), aujourdhui)).isEqualTo(TrancheAchat.BON_COMMANDE);
        assertThat(parametres.trancheAchat(fcfa(15_000_000), aujourdhui)).isEqualTo(TrancheAchat.LETTRE_COMMANDE);
        assertThat(parametres.trancheAchat(fcfa(50_000_000), aujourdhui)).isEqualTo(TrancheAchat.MARCHE);
    }

    @Test
    @DisplayName("Bon de commande porté à 750 000 au 01/03/2027 : 500 000 la veille, 750 000 dès le 01/03")
    void nouvelleValeurDatee() {
        connecte(CHEF_BUDGET);
        var soumission = adapter.initProgrammer(new ProgrammerValeurInput(CodeParametre.ACHAT_BON_COMMANDE.name(),
                fcfa(750_000), DATE_EFFET, "Note de service n° 012/DG du 15/02/2027"));
        assertThat(parametres.valeur(CodeParametre.ACHAT_BON_COMMANDE, DATE_EFFET))
                .as("rien ne change avant la validation").isEqualByComparingTo("500000");

        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();

        assertThat(parametres.valeur(CodeParametre.ACHAT_BON_COMMANDE, VEILLE)).isEqualByComparingTo("500000");
        assertThat(parametres.valeur(CodeParametre.ACHAT_BON_COMMANDE, DATE_EFFET)).isEqualByComparingTo("750000");
        assertThat(parametres.trancheAchat(fcfa(600_000), VEILLE)).isEqualTo(TrancheAchat.BON_COMMANDE);
        assertThat(parametres.trancheAchat(fcfa(600_000), DATE_EFFET)).isEqualTo(TrancheAchat.TROIS_PRO_FORMA);
    }

    @Test
    @DisplayName("Une seconde valeur à la même date d'effet est refusée")
    void valeurDejaProgrammee() {
        connecte(CHEF_BUDGET);
        var soumission = adapter.initProgrammer(new ProgrammerValeurInput(CodeParametre.ACHAT_BON_COMMANDE.name(),
                fcfa(750_000), DATE_EFFET, "Note de service n° 012/DG"));
        connecte(VALIDATEUR);
        adapter.decider(new DeciderDemandeInput(soumission.requestId(), MakerCheckerStatus.ACCEPTED, null));
        em.flush();
        em.clear();

        connecte(CHEF_BUDGET);
        assertThatThrownBy(() -> adapter.initProgrammer(new ProgrammerValeurInput(
                CodeParametre.ACHAT_BON_COMMANDE.name(), fcfa(800_000), DATE_EFFET, "Note de service n° 013/DG")))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "VALEUR_DEJA_PROGRAMMEE");
    }
}
