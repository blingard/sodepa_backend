package com.sodepa.erp.budgetaire.liquidation;

import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.application.inputs.TraiterAnomalieInput;
import com.sodepa.erp.budgetaire.anomalie.application.outputs.AnomalieOutput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.entities.EtatAnomalie;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.EngagementInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.MoteurExecution;
import com.sodepa.erp.budgetaire.liquidation.application.LiquidationPrononcee;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ComplementInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.TypeLiquidation;
import com.sodepa.erp.budgetaire.paiement.application.ResultatPaiement;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** US-BUD-214 à 216 : liquider, compléter un bon trop court, constater les paiements, sur PostgreSQL. */
@DisplayName("US-BUD-214 à 216 — liquidation, engagement complémentaire et paiement")
class LiquidationIntegrationTest extends AvecEngagements {

    @Autowired private LiquidationAdapter liquidations;
    @Autowired private PaiementAdapter paiements;
    @Autowired private AnomalieAdapter anomalies;
    @Autowired private AnnulationEngagementAdapter annulations;
    @Autowired private BonCommandeRepository commandes;
    @Autowired private MoteurExecution moteur;

    private UUID bon;
    private String numero;

    /** Vaccins pour 2 300 000, bon signé par le directeur, qui liquide ensuite. */
    @BeforeEach
    void bonDeVaccins() {
        bon = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L).id(), vaccins, 2_300_000L)
                .engagement().id();
    }

    private void signer() {
        numero = signerEnUnite(bon).engagement().numero();
    }

    private static Map<TypePiece, MultipartFile> pieces(TypePiece... types) {
        return Arrays.stream(types).collect(Collectors.toMap(t -> t, t -> pdf(t.name())));
    }

    private static Map<TypePiece, MultipartFile> dossier() {
        return pieces(TypePiece.FACTURE, TypePiece.SERVICE_FAIT, TypePiece.PV_RECEPTION);
    }

    private LiquidationOutput facture(String reference, long montant, boolean definitive) {
        return liquidations.liquider(new LiquiderInput(bon, null, reference, LocalDate.of(2026, 11, 28), montant,
                definitive, null, dossier()));
    }

    private ResultatPaiement payer(String cle, long montant) {
        return paiements.constater(new ConstaterPaiementInput(cle, numero, montant, LocalDate.of(2026, 11, 30),
                ModePaiement.VIREMENT, "VIR-" + cle));
    }

    @Nested
    @DisplayName("US-BUD-214 — Liquider")
    class Liquider {

        @Test
        @DisplayName("Liquidation totale : liquidé 2 300 000, disponible inchangé, Comptabilité et Trésorerie prévenues")
        void totale() {
            String comptable = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_COMPTA", jeu.ndokayo), "Chef", "Comptable");
            String financier = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_FIN", jeu.ndokayo), "Chef", "Financier");
            signer();
            long disponible = situation(vaccins).disponible();

            LiquidationOutput l = facture("F-101", 2_300_000L, false);

            assertThat(l.numero()).isEqualTo("LIQ-2027-IT_NDOKAYO-0001");
            assertThat(l.montant()).isEqualTo(2_300_000L);
            assertThat(l.montantEnAttente()).isZero();
            assertThat(l.pieces()).hasSize(3);
            assertThat(l.imputations()).singleElement().satisfies(i -> assertThat(i.ligneId()).isEqualTo(vaccins));
            assertThat(situation(vaccins)).satisfies(s -> {
                assertThat(s.liquide()).isEqualTo(2_300_000L);
                assertThat(s.disponible()).isEqualTo(disponible);
            });
            assertThat(engagements.consulter(bon).engagement().etat()).isEqualTo(EtatEngagement.LIQUIDE);
            assertThat(commandes.findByEngagementId(bon).orElseThrow().getEtat()).isEqualTo(EtatBonCommande.EXECUTE);
            assertThat(messagesPour(comptable)).hasSize(1);
            assertThat(messagesPour(financier)).singleElement()
                    .satisfies(m -> assertThat(compact(m.message())).contains("F-101", "2300000FCFA"));
            assertThat(evenements.stream(LiquidationPrononcee.class)).hasSize(1);
        }

        @Test
        @DisplayName("Partielle puis définitive : 2 200 000 liquidés, le reliquat de 100 000 redevient disponible")
        void partiellePuisDefinitive() {
            signer();
            facture("F-1", 1_500_000L, false);
            assertThat(engagements.consulter(bon).engagement().etat()).isEqualTo(EtatEngagement.LIQUIDE_PARTIELLEMENT);
            assertThatThrownBy(() -> facture("f-1", 1_000L, false)).satisfies(refus("FACTURE_DEJA_LIQUIDEE"));

            facture("F-2", 700_000L, true);

            assertThat(situation(vaccins)).satisfies(s -> {
                assertThat(s.liquide()).isEqualTo(2_200_000L);
                assertThat(s.engage()).isEqualTo(2_200_000L);
                assertThat(s.disponible()).isEqualTo(7_800_000L);
            });
            assertThat(engagements.consulter(bon).engagement().etat()).isEqualTo(EtatEngagement.LIQUIDE);
            assertThatThrownBy(() -> facture("F-3", 1_000L, false)).satisfies(refus("ENGAGEMENT_NON_LIQUIDABLE"));
        }

        @Test
        @DisplayName("Bon non signé, pièce manquante nommée, facture datée de demain, auteur du bon : refus")
        void refusMetier() {
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> facture("F-1", 1_000L, false)).satisfies(refus("ENGAGEMENT_NON_LIQUIDABLE"))
                    .hasMessageContaining("n'est pas signé");
            signer();
            assertThatThrownBy(() -> liquidations.liquider(new LiquiderInput(bon, null, "F-1", null, 1_000L, false, null,
                    pieces(TypePiece.FACTURE, TypePiece.SERVICE_FAIT))))
                    .satisfies(refus("PIECES_DE_LIQUIDATION_MANQUANTES")).hasMessageContaining("rocès-verbal")
                    .hasMessageNotContaining("Facture");
            assertThatThrownBy(() -> liquidations.liquider(new LiquiderInput(bon, null, "F-1", LocalDate.of(2026, 12, 1),
                    1_000L, false, null, dossier()))).satisfies(refus("DATE_FUTURE"));
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> facture("F-1", 1_000L, false)).satisfies(refus("LIQUIDATION_PAR_SON_AUTEUR"));
        }

        @Test
        @DisplayName("Bon sur deux lignes : réparti dans l'ordre, ou comme l'ordonnateur l'indique, au montant exact")
        void repartition() {
            connecteEnUnite(csafc);
            UUID deux = direct(TypeDepense.CONTRAT, List.of(new ImputationLigne(vaccins, 300_000L),
                    new ImputationLigne(suivi, 200_000L))).engagement().id();
            signerEnUnite(deux);
            assertThatThrownBy(() -> liquidations.liquider(new LiquiderInput(deux, null, "F-9", null, 350_000L, false,
                    sur(suivi, 100_000L), pieces(TypePiece.FACTURE)))).satisfies(refus("REPARTITION_INEXACTE"));

            liquidations.liquider(new LiquiderInput(deux, null, "F-9", null, 350_000L, false, null,
                    pieces(TypePiece.FACTURE)));

            assertThat(situation(vaccins).liquide()).isEqualTo(300_000L);
            assertThat(situation(suivi).liquide()).isEqualTo(50_000L);
        }
    }

    @Nested
    @DisplayName("US-BUD-215 — Facture supérieure au bon")
    class Complement {

        @Test
        @DisplayName("Écart couvert : 2 300 000 liquidés, complément de 150 000 au même circuit, solde liquidé à sa signature")
        void couvert() {
            signer();
            LiquidationOutput l = facture("F-7", 2_450_000L, false);
            assertThat(l.montant()).isEqualTo(2_300_000L);
            assertThat(l.montantEnAttente()).isEqualTo(150_000L);
            assertThat(l.complementAEtablir()).isTrue();
            assertThat(l.motifAttente()).isEqualTo("engagement complémentaire à établir");

            connecteEnUnite(csafc);
            EngagementDetailOutput complement = liquidations.completer(new ComplementInput(l.id(), null));
            assertThat(complement.engagement().montant()).isEqualTo(150_000L);
            assertThatThrownBy(() -> liquidations.completer(new ComplementInput(l.id(), null)))
                    .satisfies(refus("COMPLEMENT_EXISTANT"));
            assertThat(enAttente().motifAttente()).endsWith("à signer");
            signerEnUnite(complement.engagement().id());

            assertThat(situation(vaccins).liquide()).isEqualTo(2_450_000L);
            assertThat(engagements.consulter(complement.engagement().id()).engagement().etat())
                    .isEqualTo(EtatEngagement.LIQUIDE);
            assertThat(liquidations.lister(new ListerLiquidationsInput(null, null, false, true, null,
                    PageRequest.of(0, 5))).content()).isEmpty();
            assertThat(liquidations.lister(new ListerLiquidationsInput(null, null, true, false, "f-7",
                    PageRequest.of(0, 5))).content()).extracting(LiquidationOutput::type)
                    .containsExactlyInAnyOrder(TypeLiquidation.FACTURE, TypeLiquidation.COMPLEMENT);
        }

        @Test
        @DisplayName("Écart non couvert : 409, la facture attend « crédit insuffisant pour l'écart »")
        void nonCouvert() {
            signer();
            // Il reste 7 700 000 sur la ligne : un autre bon n'en laisse que 50 000.
            moteur.executer(DemandeOperation.engagement(new EngagementInput("AUTRE", new PieceOrigine("TEST", "TEST", "T"),
                    null, null, ImputationLigne.pourLeJournal(sur(vaccins, 7_650_000L))))).exigerAcceptee();
            LiquidationOutput l = facture("F-7", 2_450_000L, false);
            assertThat(l.motifAttente()).isEqualTo("crédit insuffisant pour l'écart");

            connecteEnUnite(csafc);
            assertThatThrownBy(() -> liquidations.completer(new ComplementInput(l.id(), null)))
                    .satisfies(refus("CREDIT_INSUFFISANT"));
            assertThat(enAttente().montantEnAttente()).isEqualTo(150_000L);
        }

        @Test
        @DisplayName("Complément annulé : un autre peut le remplacer")
        void complementAnnule() {
            signer();
            LiquidationOutput l = facture("F-7", 2_450_000L, false);
            connecteEnUnite(csafc);
            UUID premier = liquidations.completer(new ComplementInput(l.id(), null)).engagement().id();
            connecteEnUnite(directeur);
            annulations.annuler(new MotifEngagementInput(premier, "Erreur"));
            assertThat(enAttente().complementAEtablir()).isTrue();

            connecteEnUnite(csafc);
            assertThat(liquidations.completer(new ComplementInput(l.id(), null)).engagement().id()).isNotEqualTo(premier);
        }

        private LiquidationOutput enAttente() {
            return liquidations.lister(new ListerLiquidationsInput(EtatLiquidation.PRONONCEE, bon, false, true, null,
                    PageRequest.of(0, 5))).content().getFirst();
        }
    }

    @Nested
    @DisplayName("US-BUD-216 — Constater un paiement")
    class Payer {

        @Test
        @DisplayName("Virement du liquidé : payé 2 300 000, reste à payer nul ; renvoyé, il ne compte qu'une fois")
        void paiement() {
            signer();
            facture("F-1", 2_300_000L, false);

            assertThat(payer("P1", 2_300_000L).exigerConstate().resteAPayerDuBon()).isZero();
            assertThat(payer("P1", 2_300_000L).exigerConstate().montant()).isEqualTo(2_300_000L);

            assertThat(situation(vaccins).paye()).isEqualTo(2_300_000L);
            assertThat(engagements.consulter(bon).engagement().etat()).isEqualTo(EtatEngagement.PAYE);
            assertThat(paiements.lister(bon)).hasSize(1);
            assertThatThrownBy(() -> payer("P1", 1_000L).exigerConstate()).satisfies(refus("CLE_DE_PAIEMENT_REUTILISEE"));
        }

        @Test
        @DisplayName("Plus que le liquidé : refusé, signalé une fois au chef du budget, qui clôt l'anomalie")
        void excessif() {
            String chef = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_BUDGET", jeu.ndokayo), "Chef", "Budget");
            signer();
            facture("F-1", 1_000_000L, false);

            assertThatThrownBy(() -> payer("P2", 1_200_000L).exigerConstate()).satisfies(refus("PAIEMENT_EXCESSIF"));
            payer("P2", 1_200_000L);

            assertThat(situation(vaccins).paye()).isZero();
            assertThat(messagesPour(chef)).filteredOn(m -> m.titre().equals("Paiement refusé")).hasSize(1);
            AnomalieOutput a = anomalies.lister(new ListerAnomaliesInput(null, PageRequest.of(0, 5))).content().getFirst();
            assertThat(a.occurrences()).isEqualTo(2);
            assertThatThrownBy(() -> anomalies.traiter(new TraiterAnomalieInput(a.id(), " ")))
                    .satisfies(refus("COMMENTAIRE_OBLIGATOIRE"));
            assertThat(anomalies.traiter(new TraiterAnomalieInput(a.id(), "Virement corrigé")).etat())
                    .isEqualTo(EtatAnomalie.TRAITEE);
            assertThatThrownBy(() -> anomalies.traiter(new TraiterAnomalieInput(a.id(), "Encore")))
                    .satisfies(refus("ANOMALIE_DEJA_TRAITEE"));
        }
    }

    @Test
    @DisplayName("US-BUD-217 — Mission de 1 200 000 : avance de 780 000 à la signature, solde sur pièces justificatives")
    void mission() {
        UUID mission = depuisVisa(visee(TypeDepense.MISSION, vaccins, 1_200_000L).id(), vaccins, 1_200_000L)
                .engagement().id();
        signerEnUnite(mission);

        assertThat(situation(vaccins)).satisfies(s -> {
            assertThat(s.engage()).isEqualTo(1_200_000L + 2_300_000L);
            assertThat(s.liquide()).isEqualTo(780_000L);
        });
        assertThat(liquidations.lister(new ListerLiquidationsInput(null, mission, true, false, null,
                PageRequest.of(0, 5))).content())
                .singleElement().satisfies(l -> {
                    assertThat(l.type()).isEqualTo(TypeLiquidation.AVANCE);
                    assertThat(l.resteAPayerDuBon()).isEqualTo(780_000L);
                });
        assertThatThrownBy(() -> liquidations.liquider(new LiquiderInput(mission, null, "OM-1", null, 420_000L, true,
                null, Map.of()))).satisfies(refus("PIECES_DE_LIQUIDATION_MANQUANTES"));
        liquidations.liquider(new LiquiderInput(mission, null, "OM-1", null, 420_000L, true, null,
                pieces(TypePiece.JUSTIFICATIFS)));
        assertThat(engagements.consulter(mission).engagement().etat()).isEqualTo(EtatEngagement.LIQUIDE);
    }
}
