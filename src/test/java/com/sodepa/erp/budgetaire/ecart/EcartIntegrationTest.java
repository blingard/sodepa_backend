package com.sodepa.erp.budgetaire.ecart;

import com.sodepa.erp.budgetaire.ecart.application.inputs.ExpliquerEcartInput;
import com.sodepa.erp.budgetaire.ecart.application.inputs.ListerEcartsInput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartOutput;
import com.sodepa.erp.budgetaire.ecart.application.outputs.EcartsDuMoisOutput;
import com.sodepa.erp.budgetaire.ecart.infrastructure.adapter.EcartAdapter;
import com.sodepa.erp.budgetaire.ecart.infrastructure.entities.NatureEcart;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.GenerationRapports;
import com.sodepa.erp.budgetaire.rapport.infrastructure.adapter.RapportAdapter;
import com.sodepa.erp.budgetaire.rapport.infrastructure.entities.TypeRapport;
import com.sodepa.erp.budgetaire.rapport.infrastructure.repo.RapportRepository;
import com.sodepa.erp.budgetaire.recette.AvecBudgetEnCours;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Octobre 2026 : dix douzièmes du crédit devraient être engagés. Les vaccins
 * (12 000 000) n'en ont que 4 000 000, le suivi sanitaire (2 400 000) est
 * liquidé au-delà de son crédit.
 */
@DisplayName("US-BUD-403 — Expliquer les dépassements et les économies")
class EcartIntegrationTest extends AvecBudgetEnCours {

    @Autowired private EcartAdapter ecarts;
    @Autowired private GenerationRapports generation;
    @Autowired private RapportAdapter rapports;
    @Autowired private RapportRepository rapportRepository;

    @BeforeEach
    void consommer() {
        engager("BE-V", vaccins2026, 4_000_000L, OCTOBRE);
        engager("BE-S", suivi2026, 3_000_000L, OCTOBRE);
        liquider("LIQ-S", "BE-S", suivi2026, 3_000_000L, OCTOBRE);
    }

    private EcartsDuMoisOutput octobre() {
        return ecarts.listerEcarts(new ListerEcartsInput(2026, 10, null));
    }

    private EcartOutput expliquer(UUID ligne, String cause, MultipartFile... pieces) {
        return ecarts.expliquer(new ExpliquerEcartInput(2026, 10, ligne, cause, List.of(pieces)));
    }

    @Test
    @DisplayName("Dépassement d'abord, puis économie au prorata du temps, sous le seuil de 50 %")
    void lister() {
        EcartsDuMoisOutput o = octobre();

        assertThat(o.seuilEconomie()).isEqualByComparingTo("50");
        assertThat(o.sansExplication()).isEqualTo(2);
        assertThat(o.ecarts()).hasSize(2);
        assertThat(o.ecarts().getFirst()).satisfies(e -> {
            assertThat(e.ligneId()).isEqualTo(suivi2026);
            assertThat(e.nature()).isEqualTo(NatureEcart.DEPASSEMENT);
            assertThat(e.montant()).isEqualTo(600_000L);
            assertThat(e.taux()).isEqualByComparingTo("125");
        });
        assertThat(o.ecarts().getLast()).satisfies(e -> {
            assertThat(e.ligneId()).isEqualTo(vaccins2026);
            assertThat(e.nature()).isEqualTo(NatureEcart.ECONOMIE);
            assertThat(e.attendu()).isEqualTo(10_000_000L);
            assertThat(e.consomme()).isEqualTo(4_000_000L);
            assertThat(e.taux()).isEqualByComparingTo("40");
        });
    }

    @Test
    @DisplayName("La moitié de l'attendu est engagée : plus d'économie à expliquer")
    void auSeuil() {
        engager("BE-V2", vaccins2026, 1_000_000L, OCTOBRE);
        assertThat(octobre().ecarts()).extracting(EcartOutput::ligneId).containsExactly(suivi2026);
    }

    @Test
    @DisplayName("Le CSAFC donne la cause et joint un justificatif, puis corrige : une seule explication")
    void expliquer() {
        connecteEnUnite(csafc);
        EcartOutput e = expliquer(suivi2026, "Épizootie de septembre.", pdf("rapport-veterinaire"));

        assertThat(e.cause()).isEqualTo("Épizootie de septembre.");
        assertThat(e.expliqueLe()).isEqualTo(MAINTENANT);
        assertThat(e.pieces()).singleElement().satisfies(p -> assertThat(p.nom()).isEqualTo("rapport-veterinaire.pdf"));
        expliquer(suivi2026, "Épizootie de septembre et octobre.");

        assertThat(octobre()).satisfies(o -> {
            assertThat(o.sansExplication()).isEqualTo(1);
            assertThat(o.ecarts().getFirst().cause()).isEqualTo("Épizootie de septembre et octobre.");
            assertThat(o.ecarts().getFirst().pieces()).as("les pièces restent").hasSize(1);
        });
    }

    @Test
    @DisplayName("Cause d'une économie : elle ne vaut plus quand la ligne passe en dépassement")
    void natureChangee() {
        expliquer(vaccins2026, "Marché en cours d'attribution.");
        engager("BE-V3", vaccins2026, 9_000_000L, OCTOBRE);
        liquider("LIQ-V3", "BE-V3", vaccins2026, 9_000_000L, OCTOBRE);
        liquider("LIQ-V", "BE-V", vaccins2026, 4_000_000L, OCTOBRE);

        assertThat(octobre().ecarts()).filteredOn(e -> e.ligneId().equals(vaccins2026)).singleElement().satisfies(e -> {
            assertThat(e.nature()).isEqualTo(NatureEcart.DEPASSEMENT);
            assertThat(e.cause()).isNull();
        });
    }

    @Test
    @DisplayName("Sans cause, sans écart, hors de son unité : refus")
    void refusMetier() {
        assertThatThrownBy(() -> expliquer(suivi2026, " ")).satisfies(refus("CAUSE_OBLIGATOIRE"));
        assertThatThrownBy(() -> expliquer(vaccins, "Ligne de 2027")).isInstanceOf(RessourceIntrouvableException.class);
        UUID faro = ligne(structureFaro, jeu.achatVaccins, jeu.produitsVeterinaires, 1_200_000L);
        connecteEnUnite(csafc);
        assertThatThrownBy(() -> expliquer(faro, "Pas la mienne")).isInstanceOf(AccesRefuseException.class);
        assertThat(octobre().ecarts()).extracting(EcartOutput::ligneId).doesNotContain(faro);
        connecte(CHEF_BUDGET);
        engager("BE-F", faro, 1_000_000L, OCTOBRE);
        assertThatThrownBy(() -> expliquer(faro, "Rien à dire")).satisfies(refus("SANS_ECART"));
    }

    @Test
    @DisplayName("Rapport remis : l'explication ne change plus")
    void rapportRemis() {
        generation.genererLaPeriodeEcoulee();
        rapports.remettreRapport(rapportRepository.trouver(TypeRapport.MENSUEL_UNITE, exercice2026, 10,
                jeu.structureNdokayo).orElseThrow().getId());

        assertThatThrownBy(() -> expliquer(suivi2026, "Trop tard")).satisfies(refus("RAPPORT_REMIS"));
    }

    @Test
    @DisplayName("La pièce se relit dans la GED, dans son périmètre")
    void piece() throws Exception {
        byte[] contenu = "%PDF-1.7 rapport-veterinaire".getBytes(StandardCharsets.UTF_8);
        when(minioService.downloadFile(anyString())).thenAnswer(i -> new ByteArrayInputStream(contenu));
        UUID id = expliquer(suivi2026, "Épizootie.", pdf("rapport-veterinaire")).pieces().getFirst().id();
        connecteEnUnite(csafc);

        assertThat(ecarts.piece(id).contenu()).isEqualTo(contenu);
        connecteEnUnite(jeu.compte("Autre", "Personne"));
        assertThatThrownBy(() -> ecarts.piece(id)).isInstanceOf(AccesRefuseException.class);
    }
}
