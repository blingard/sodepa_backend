package com.sodepa.erp.budgetaire.liquidation;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.RapprochementEcriture;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.repo.LiquidationRepository;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.EcritureEntity;
import com.sodepa.erp.comptabilite.generale.infrastructure.entities.LigneEcritureEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** L'écriture constate la liquidation sans rien changer au budget (US-BUD-243, RG-BUD-031 et 039). */
class RapprochementEcritureIntegrationTest extends AvecEngagements {

    @Autowired private RapprochementEcriture rapprochement;
    @Autowired private LiquidationAdapter liquidations;
    @Autowired private LiquidationRepository liquidationRepository;
    @Autowired private AnomalieAdapter anomalies;

    private LiquidationOutput liquidation;

    @BeforeEach
    void contratLiquide() {
        UUID bon = bonSigne(vaccins, 500_000L);
        liquidation = liquidations.liquider(new LiquiderInput(bon, null, "F-77", LocalDate.of(2026, 11, 28), 500_000L,
                false, null, Map.of(TypePiece.FACTURE, pdf("f"))));
    }

    private static EcritureEntity ecriture(String piece, String libelle, String compte) {
        EcritureEntity e = EcritureEntity.builder().id(UUID.randomUUID()).numeroPiece(piece).libelle(libelle).build();
        e.addLigne(LigneEcritureEntity.builder().compteCode(compte).debit(BigDecimal.valueOf(500_000)).build());
        e.addLigne(LigneEcritureEntity.builder().compteCode("4011").credit(BigDecimal.valueOf(500_000)).build());
        return e;
    }

    private List<String> signalees() {
        return anomalies.lister(new ListerAnomaliesInput(null, PageRequest.of(0, 5))).content().stream()
                .map(AnomalieOutput::message).toList();
    }

    @Test
    @DisplayName("Numéro de liquidation cité : rapprochée, montants du budget inchangés, première écriture gardée")
    void parNumero() {
        SituationLigne avant = situation(vaccins);

        rapprochement.rapprocher(ecriture("OD-12", "Achat vaccins " + liquidation.numero(), "6042"));
        rapprochement.rapprocher(ecriture("OD-13", "Régularisation " + liquidation.numero(), "6042"));

        assertThat(liquidationRepository.findByNumero(liquidation.numero()).orElseThrow()).satisfies(l -> {
            assertThat(l.getEcriturePiece()).isEqualTo("OD-12");
            assertThat(l.getRapprocheeLe()).isEqualTo(MAINTENANT);
        });
        assertThat(situation(vaccins)).isEqualTo(avant);
        assertThat(signalees()).isEmpty();
    }

    @Test
    @DisplayName("Facture prise comme pièce comptable : rapprochée sans citer la liquidation")
    void parFacture() {
        rapprochement.rapprocher(ecriture("f-77", "Facture Vetcam", "6042"));

        assertThat(liquidationRepository.findByNumero(liquidation.numero()).orElseThrow().getEcriturePiece())
                .isEqualTo("f-77");
    }

    @Test
    @DisplayName("Numéro cité introuvable : signalé ; écriture sans dépense ni référence : ignorée")
    void introuvable() {
        rapprochement.rapprocher(ecriture("OD-14", "Achat LIQ-2027-DAF-0999", "6042"));
        assertThat(signalees()).singleElement().satisfies(m -> assertThat(m).contains("OD-14", "LIQ-2027-DAF-0999"));

        rapprochement.rapprocher(ecriture("OD-15", "Virement LIQ-2027-DAF-0998", "5211"));
        rapprochement.rapprocher(ecriture("OD-16", "Dotation aux amortissements", "6813"));
        assertThat(signalees()).hasSize(1);
    }
}
