package com.sodepa.erp.budgetaire.cloture;

import com.sodepa.erp.budgetaire.cloture.application.inputs.DeciderReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.DesignerLigneInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ExporterClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ListerRestesInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.ProposerReportsInput;
import com.sodepa.erp.budgetaire.cloture.application.inputs.RefuserClotureInput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ClotureOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ReportOutput;
import com.sodepa.erp.budgetaire.cloture.application.outputs.ResteOutput;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ClotureAdapter;
import com.sodepa.erp.budgetaire.cloture.infrastructure.adapter.ReportAdapter;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.EtatReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReport;
import com.sodepa.erp.budgetaire.cloture.infrastructure.entities.NatureReste;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EngagementEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.EngagementRepository;
import com.sodepa.erp.budgetaire.execution.application.inputs.Imputation;
import com.sodepa.erp.budgetaire.execution.application.inputs.OperationInput;
import com.sodepa.erp.budgetaire.execution.application.inputs.PieceOrigine;
import com.sodepa.erp.budgetaire.execution.infrastructure.adapter.DemandeOperation;
import com.sodepa.erp.budgetaire.exercice.infrastructure.adapter.ExerciceBudgetaireAdapter;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.paiement.application.ResultatPaiement;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;
import com.sodepa.erp.budgetaire.recette.AvecBudgetEnCours;
import com.sodepa.erp.budgetaire.recette.infrastructure.entities.EtatEncaissement;
import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/**
 * Clôture de 2025, vue du 30/11/2026, avec 2026 pour exercice suivant. Le
 * bon du guide : 2 300 000 de vaccins, liquidés pour 1 500 000 et payés pour
 * 1 000 000.
 */
@DisplayName("US-BUD-407 et 408 — Clôture d'un exercice et report de ses restes")
class ClotureIntegrationTest extends AvecBudgetEnCours {

    @Autowired private ClotureAdapter clotures;
    @Autowired private ReportAdapter reports;
    @Autowired private LiquidationAdapter liquidations;
    @Autowired private PaiementAdapter paiements;
    @Autowired private EngagementRepository engagementRepository;
    @Autowired private BonCommandeRepository commandes;
    @Autowired private ExerciceBudgetaireAdapter exercices;

    private UUID exercice2025;
    private UUID vaccins2025;
    private UUID ventes2025;
    private UUID bon;
    private String numero;

    @BeforeEach
    void exerciceAClore() {
        exercice2025 = jeu.ajouterExercice(2025, EtatExercice.EXECUTOIRE);
        vaccins2025 = ligne2025(jeu.achatVaccins, jeu.produitsVeterinaires, 10_000_000L);
        ventes2025 = ligne2025(jeu.suiviSanitaire, jeu.ventesBovins, 50_000_000L);
        jeu.habiliter(jeu.ajouterPoste("POSTE_DG", jeu.ndokayo), Permissions.CLORE_BUDGET_EXERCICE);
        bon = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins2025, 2_300_000L).id(), vaccins2025, 2_300_000L)
                .engagement().id();
        numero = signerEnUnite(bon).engagement().numero();
        liquidations.liquider(new LiquiderInput(bon, null, "F-1", LocalDate.of(2025, 12, 20), 1_500_000L, false, null,
                Map.of(TypePiece.FACTURE, pdf("f"), TypePiece.SERVICE_FAIT, pdf("s"), TypePiece.PV_RECEPTION, pdf("pv"))));
        payer("VIR-1", 1_000_000L);
        connecte(CHEF_BUDGET);
    }

    private UUID ligne2025(UUID element, UUID nature, long credit) {
        UUID id = jeu.ligneDe(exercice2025, jeu.structureNdokayo, element, nature, credit);
        moteur.executer(DemandeOperation.ouverture(new OperationInput("ouverture-" + id, new PieceOrigine("BUDGET",
                "DECISION_EXECUTOIRE", "DG-2025-001"), LocalDate.of(2025, 1, 1), List.of(new Imputation(id, credit)))))
                .exigerAcceptee();
        return id;
    }

    private ResultatPaiement payer(String reference, long montant) {
        return paiements.constater(new ConstaterPaiementInput("CLE-" + reference, numero, montant, null,
                ModePaiement.VIREMENT, reference));
    }

    private List<ReportOutput> proposer(NatureReport... natures) {
        connecte(CHEF_BUDGET);
        return reports.proposerReports(new ProposerReportsInput(2025, Arrays.stream(natures)
                .map(n -> new ProposerReportsInput.ResteAReporter(bon, n)).toList()));
    }

    private List<ReportOutput> decider(List<ReportOutput> proposes) {
        connecte(DG);
        return reports.deciderReports(new DeciderReportsInput(2025, proposes.stream().map(ReportOutput::id).toList(),
                true, null));
    }

    private void toutReporter() {
        decider(proposer(NatureReport.ENGAGEMENT, NatureReport.PAIEMENT));
    }

    private PageRecord<ResteOutput> restesDePage(int page, int taille) {
        return clotures.listerRestes(new ListerRestesInput(2025, PageRequest.of(page, taille)));
    }

    private ClotureOutput clore() {
        connecte(CHEF_BUDGET);
        clotures.demanderCloture(2025);
        connecte(DG);
        return clotures.validerCloture(2025);
    }

    @Nested
    @DisplayName("Restes et clôture")
    class Cloture {

        @Test
        @DisplayName("Les quatre restes sont listés, et bloquent la demande avec leur montant")
        void restes() {
            UUID mise = visee(TypeDepense.ACQUISITION, vaccins2025, 700_000L).id();
            connecte(CHEF_BUDGET);
            ligne2025(jeu.achatVaccins, jeu.ventesBovins, 1_000_000L);
            encaisser("Q-25", 90_000L, LocalDate.of(2025, 12, 30));

            assertThat(clotures.etatCloture(2025)).satisfies(e -> {
                assertThat(e.restes()).isEqualTo(4);
                assertThat(e.nonTraites()).isEqualTo(4);
                assertThat(e.montantNonTraite()).isEqualTo(2_090_000L);
                assertThat(e.suivantExecutoire()).isTrue();
            });
            assertThat(restesDePage(0, 3)).satisfies(p -> {
                assertThat(p.totalElements()).isEqualTo(4);
                assertThat(p.totalPages()).isEqualTo(2);
                assertThat(p.content()).extracting(ResteOutput::nature, ResteOutput::montant).containsExactly(
                        tuple(NatureReste.MISE_DE_COTE, 700_000L), tuple(NatureReste.ENGAGEMENT, 800_000L),
                        tuple(NatureReste.PAIEMENT, 500_000L));
            });
            assertThat(restesDePage(1, 3).content()).extracting(ResteOutput::nature)
                    .containsExactly(NatureReste.ENCAISSEMENT);
            assertThat(restesDePage(9, 3).content()).as("page au-delà de la dernière").isEmpty();
            assertThatThrownBy(() -> clotures.demanderCloture(2025)).satisfies(refus("RESTES_NON_TRAITES"))
                    .extracting("details").asInstanceOf(InstanceOfAssertFactories.MAP)
                    .containsEntry("nombre", 4).containsEntry("montant", 2_090_000L);

            visas.liberer(new DecisionVisaInput(mise, "Achat abandonné"));
            assertThat(clotures.etatCloture(2025).nonTraites()).isEqualTo(3);
        }

        @Test
        @DisplayName("Restes traités : demandée par le Budget, validée par le DG, l'exercice est clos")
        void validation() {
            String dg = jeu.titulaire(posteDg(), "Denis", "Dg");
            toutReporter();
            connecte(CHEF_BUDGET);
            clotures.demanderCloture(2025);
            assertThat(messagesPour(dg)).as("les reports, puis la clôture").hasSize(2);
            assertThatThrownBy(() -> clotures.demanderCloture(2025)).satisfies(refus("CLOTURE_DEJA_DEMANDEE"));
            assertThatThrownBy(() -> clotures.validerCloture(2025)).satisfies(refus("DECISION_PAR_LE_DEMANDEUR"));

            connecte(DG);
            assertThat(clotures.etatCloture(2025).aValider()).isTrue();
            ClotureOutput clos = clotures.validerCloture(2025);

            assertThat(clos.etat()).isEqualTo(EtatExercice.CLOS);
            assertThat(clos.closLe()).isEqualTo(MAINTENANT);
            assertThat(clos.creditsNonConsommes()).as("10 000 000 − 1 500 000 liquidés").isEqualTo(8_500_000L);
            assertThat(situation(vaccins2025).creditOuvert()).as("les taux de l'année restent justes").isEqualTo(10_000_000L);
            assertThat(exercices.consulter(2025).creditsAnnules()).isEqualTo(8_500_000L);
        }

        @Test
        @DisplayName("Exercice clos : plus aucun visa, engagement ni recette, hors paiement des dettes reportées")
        void plusRien() {
            toutReporter();
            clore();

            assertThatThrownBy(() -> visee(TypeDepense.ACQUISITION, vaccins2025, 100_000L)).isInstanceOf(ApiException.class);
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> direct(TypeDepense.CONTRAT, sur(vaccins2025, 100_000L)))
                    .isInstanceOf(ApiException.class);
            connecte(CHEF_BUDGET);
            assertThat(encaisser("Q-26", 90_000L, LocalDate.of(2025, 12, 30))).satisfies(e -> {
                assertThat(e.etat()).isEqualTo(EtatEncaissement.A_IMPUTER);
                assertThat(e.motifAttente()).contains("clos");
            });

            assertThat(payer("VIR-2", 500_000L).code()).isNull();
            assertThat(situation(vaccins2025).paye()).isEqualTo(1_500_000L);
            assertThat(payer("VIR-3", 1L).code()).isEqualTo("PAIEMENT_EXCESSIF");
            assertThatThrownBy(() -> clotures.demanderCloture(2025)).satisfies(refus("EXERCICE_CLOS"));
            assertThatThrownBy(() -> reports.proposerReports(new ProposerReportsInput(2025, List.of(
                    new ProposerReportsInput.ResteAReporter(bon, NatureReport.PAIEMENT))))).satisfies(refus("EXERCICE_CLOS"));
        }

        @Test
        @DisplayName("Une dépense engagée entre la demande et la validation empêche la clôture")
        void resteArriveEntreTemps() {
            toutReporter();
            connecte(CHEF_BUDGET);
            clotures.demanderCloture(2025);
            bonSigne(vaccins2025, 200_000L);
            connecte(DG);

            assertThatThrownBy(() -> clotures.validerCloture(2025)).satisfies(refus("RESTES_NON_TRAITES"));
        }

        @Test
        @DisplayName("Refusée avec un motif, puis redemandée ; année en cours : trop tôt")
        void refusEtDate() {
            toutReporter();
            connecte(CHEF_BUDGET);
            clotures.demanderCloture(2025);
            connecte(DG);
            assertThatThrownBy(() -> clotures.refuserCloture(new RefuserClotureInput(2025, null)))
                    .satisfies(refus("MOTIF_OBLIGATOIRE"));
            assertThat(clotures.refuserCloture(new RefuserClotureInput(2025, "Attendre l'audit"))).satisfies(e -> {
                assertThat(e.motifRefus()).isEqualTo("Attendre l'audit");
                assertThat(e.demandeeLe()).isNull();
            });
            assertThatThrownBy(() -> clotures.validerCloture(2025)).satisfies(refus("CLOTURE_NON_DEMANDEE"));
            assertThat(clore().etat()).isEqualTo(EtatExercice.CLOS);

            assertThatThrownBy(() -> clotures.demanderCloture(2026)).satisfies(refus("CLOTURE_PREMATUREE"));
        }

        @Test
        @DisplayName("État des restes exporté ; réservé à qui voit toutes les structures")
        void exportEtAcces() {
            assertThat(clotures.exporterCloture(new ExporterClotureInput(2025, FormatExport.XLSX)).nomFichier())
                    .startsWith("restes-2025");
            assertThat(clotures.exporterCloture(new ExporterClotureInput(2025, FormatExport.PDF)).contenu())
                    .startsWith("%PDF".getBytes());
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> clotures.etatCloture(2025)).isInstanceOf(AccesRefuseException.class);
        }
    }

    @Nested
    @DisplayName("Reports")
    class Reports {

        @Test
        @DisplayName("800 000 désengagés en 2025 et engagés en 2026, avec la référence du bon d'origine")
        void engagement() {
            long disponible = situation(vaccins2026).disponible();
            List<ReportOutput> proposes = proposer(NatureReport.ENGAGEMENT);
            assertThat(proposes).singleElement().satisfies(r -> {
                assertThat(r.montant()).isEqualTo(800_000L);
                assertThat(r.ligneADesigner()).isFalse();
                assertThat(r.lignes()).singleElement().satisfies(l -> assertThat(l.ligneCibleId()).isEqualTo(vaccins2026));
            });
            assertThatThrownBy(() -> proposer(NatureReport.ENGAGEMENT)).satisfies(refus("REPORT_DEJA_PROPOSE"));

            ReportOutput decide = decider(proposes).getFirst();

            assertThat(decide.etat()).isEqualTo(EtatReport.DECIDE);
            assertThat(situation(vaccins2025)).satisfies(s -> {
                assertThat(s.engage()).isEqualTo(1_500_000L);
                assertThat(s.disponible()).isEqualTo(8_500_000L);
            });
            assertThat(situation(vaccins2026).disponible()).isEqualTo(disponible - 800_000L);
            EngagementEntity repris = engagementRepository.findById(decide.engagementReporteId()).orElseThrow();
            assertThat(repris.getNumero()).startsWith("BE-2026-").isEqualTo(decide.engagementReporteNumero());
            assertThat(repris.getReferencePiece()).isEqualTo(numero);
            assertThat(repris.getMontant()).isEqualTo(800_000L);
            assertThat(repris.getEtat()).isEqualTo(EtatEngagement.SIGNE);
            assertThat(commandes.findByEngagementId(repris.getId())).as("la commande suit son bon").isPresent();
            assertThat(commandes.findByEngagementId(bon)).isEmpty();

            connecteEnUnite(directeur);
            liquidations.liquider(new LiquiderInput(repris.getId(), null, "F-2", null, 800_000L, true, null,
                    Map.of(TypePiece.FACTURE, pdf("f2"), TypePiece.SERVICE_FAIT, pdf("s2"), TypePiece.PV_RECEPTION, pdf("pv2"))));
            assertThat(situation(vaccins2026).liquide()).isEqualTo(800_000L);
        }

        @Test
        @DisplayName("Aucune ligne équivalente en 2026 : le report n'aboutit pas tant qu'elle n'est pas désignée")
        void ligneADesigner() {
            UUID carburant = ligne2025(jeu.achatVaccins, jeu.ajouterNature("6053", "Carburant"), 5_000_000L);
            bon = bonSigne(carburant, 400_000L);
            List<ReportOutput> proposes = proposer(NatureReport.ENGAGEMENT);
            UUID id = proposes.getFirst().id();
            assertThat(proposes.getFirst().ligneADesigner()).isTrue();
            assertThat(proposes.getFirst().lignes().getFirst().structureId()).isEqualTo(jeu.structureNdokayo);
            assertThatThrownBy(() -> decider(proposes)).satisfies(refus("LIGNE_A_DESIGNER"));

            connecte(CHEF_BUDGET);
            UUID faro = ligne(structureFaro, jeu.achatVaccins, jeu.produitsVeterinaires, 1_000_000L);
            for (UUID invalide : List.of(faro, vaccins2025, ventes2026)) {
                assertThatThrownBy(() -> reports.designerLigne(new DesignerLigneInput(2025, id, carburant, invalide)))
                        .satisfies(refus("LIGNE_DE_REPORT_INVALIDE"));
            }
            assertThat(reports.designerLigne(new DesignerLigneInput(2025, id, carburant, suivi2026)).ligneADesigner()).isFalse();

            decider(proposes);
            assertThat(situation(suivi2026).engage()).isEqualTo(400_000L);
            assertThat(situation(carburant).engage()).isZero();
        }

        @Test
        @DisplayName("Crédit de 2026 insuffisant : refus chiffré")
        void creditInsuffisant() {
            engager("BE-TOUT", vaccins2026, 11_500_000L, OCTOBRE);
            List<ReportOutput> proposes = proposer(NatureReport.ENGAGEMENT);
            assertThatThrownBy(() -> decider(proposes)).satisfies(refus("CREDIT_INSUFFISANT"));
        }

        @Test
        @DisplayName("Reste à payer : rien ne bouge au journal, le reste compte pour traité")
        void resteAPayer() {
            SituationLigne avant = situation(vaccins2025);
            decider(proposer(NatureReport.PAIEMENT));

            assertThat(situation(vaccins2025)).isEqualTo(avant);
            connecte(CHEF_BUDGET);
            assertThat(restesDePage(0, 100).content()).filteredOn(r -> r.nature() == NatureReste.PAIEMENT)
                    .singleElement().satisfies(r -> assertThat(r.traite()).isTrue());
        }

        @Test
        @DisplayName("Refusé, il se propose de nouveau ; le proposant ne décide pas ; un bon soldé n'a rien à reporter")
        void refuse() {
            List<ReportOutput> proposes = proposer(NatureReport.PAIEMENT);
            List<UUID> ids = List.of(proposes.getFirst().id());
            assertThatThrownBy(() -> reports.deciderReports(new DeciderReportsInput(2025, ids, true, null)))
                    .satisfies(refus("DECISION_PAR_LE_DEMANDEUR"));
            connecte(DG);
            assertThatThrownBy(() -> reports.deciderReports(new DeciderReportsInput(2025, ids, false, "")))
                    .satisfies(refus("MOTIF_OBLIGATOIRE"));
            assertThat(reports.deciderReports(new DeciderReportsInput(2025, ids, false, "Payez avant le 31")).getFirst()
                    .motifRefus()).isEqualTo("Payez avant le 31");
            assertThatThrownBy(() -> reports.deciderReports(new DeciderReportsInput(2025, ids, true, null)))
                    .satisfies(refus("REPORT_DEJA_DECIDE"));

            assertThat(proposer(NatureReport.PAIEMENT)).hasSize(1);
            payer("VIR-2", 500_000L);
            connecte(DG);
            UUID dernier = clotures.etatCloture(2025).reports().getLast().id();
            assertThatThrownBy(() -> reports.deciderReports(new DeciderReportsInput(2025, List.of(dernier), true, null)))
                    .satisfies(refus("SANS_RESTE"));
        }
    }

    private UUID posteDg() {
        return (UUID) em.getEntityManager().createQuery("select p.id from PosteEntity p where p.codePoste = 'POSTE_DG'")
                .getSingleResult();
    }
}
