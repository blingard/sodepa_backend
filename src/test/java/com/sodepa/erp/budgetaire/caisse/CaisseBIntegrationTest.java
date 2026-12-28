package com.sodepa.erp.budgetaire.caisse;

import com.sodepa.erp.budgetaire.caisse.application.inputs.JustifierInput;
import com.sodepa.erp.budgetaire.caisse.application.inputs.ReapprovisionnerInput;
import com.sodepa.erp.budgetaire.caisse.infrastructure.adapter.CaisseBAdapter;
import com.sodepa.erp.budgetaire.depense.application.outputs.ImputationOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-222 : réapprovisionner la caisse B, puis imputer ses dépenses, sur PostgreSQL. */
@DisplayName("US-BUD-222 — caisse B")
class CaisseBIntegrationTest extends AvecEngagements {

    @Autowired private CaisseBAdapter caisse;
    @Autowired private PaiementAdapter paiements;

    private UUID ligneCaisse;

    @BeforeEach
    void ligneDeCaisse() {
        ligneCaisse = jeu.ligne(jeu.suiviSanitaire, jeu.ajouterNature("6381", "Caisse B"), 20_000_000L);
        ouvrir(ligneCaisse, 20_000_000L);
        connecteEnUnite(csafc);
    }

    private EngagementDetailOutput reapprovisionner(long montant) {
        connecteEnUnite(csafc);
        return caisse.reapprovisionner(new ReapprovisionnerInput("DR-1", "Régisseur du ranch",
                sur(ligneCaisse, montant), pdf("demande")));
    }

    private LiquidationOutput justifier(UUID bon, List<ImputationLigne> depenses) {
        return caisse.justifier(new JustifierInput(bon, "EJ-1", depenses, pdf("etat")));
    }

    @Test
    @DisplayName("Réapprovisionnement de 1 500 000 engagé ; justifié de 1 380 000, chaque dépense va sur sa ligne")
    void reapprovisionnerPuisJustifier() {
        EngagementDetailOutput be = reapprovisionner(1_500_000L);
        UUID bon = be.engagement().id();
        assertThat(be.pieces()).hasSize(1);
        assertThat(situation(ligneCaisse).engage()).isEqualTo(1_500_000L);
        List<ImputationLigne> depenses = List.of(new ImputationLigne(vaccins, 1_000_000L),
                new ImputationLigne(suivi, 380_000L));
        assertThatThrownBy(() -> justifier(bon, depenses)).satisfies(refus("RIEN_A_JUSTIFIER"));
        String numero = signerEnUnite(bon).engagement().numero();
        assertThat(paiements.constater(new ConstaterPaiementInput("C1", numero, 1_500_000L, null, ModePaiement.ESPECES,
                "REM-1")).code()).isEqualTo("CAISSE_B_A_JUSTIFIER");
        connecteEnUnite(csafc);
        assertThatThrownBy(() -> justifier(bon, sur(ligneCaisse, 1_000L))).satisfies(refus("LIGNES_DE_JUSTIFICATION"));
        assertThatThrownBy(() -> justifier(bon, sur(vaccins, 1_600_000L))).satisfies(refus("JUSTIFICATION_EXCESSIVE"));

        LiquidationOutput justification = justifier(bon, depenses);

        assertThat(justification.montant()).isEqualTo(1_380_000L);
        assertThat(justification.imputations()).extracting(ImputationOutput::ligneId).containsExactly(vaccins, suivi);
        assertThat(justification.pieces()).hasSize(1);
        assertThat(situation(vaccins)).satisfies(s -> {
            assertThat(s.engage()).isEqualTo(1_000_000L);
            assertThat(s.paye()).isEqualTo(1_000_000L);
        });
        assertThat(situation(suivi).liquide()).isEqualTo(380_000L);
        assertThat(situation(ligneCaisse).engage()).as("reste en caisse").isEqualTo(120_000L);
        assertThat(engagements.consulter(bon).engagement().montantLiquide()).isEqualTo(1_380_000L);
        assertThat(caisse.lister()).singleElement().satisfies(c -> {
            assertThat(c.structure()).isEqualTo("Ranch de Ndokayo");
            assertThat(c.encours()).isEqualTo(120_000L);
            assertThat(c.possible()).isEqualTo(7_380_000L);
        });
    }

    @Test
    @DisplayName("Au-delà de 7 500 000 en caisse, le réapprovisionnement est refusé")
    void plafond() {
        reapprovisionner(6_000_000L);
        assertThatThrownBy(() -> reapprovisionner(1_500_001L)).satisfies(refus("PLAFOND_CAISSE_B"))
                .satisfies(e -> assertThat(compact(e.getMessage())).contains("7500001FCFA", "7500000FCFA"));
    }
}
