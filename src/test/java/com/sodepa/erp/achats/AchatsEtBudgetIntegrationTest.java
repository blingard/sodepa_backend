package com.sodepa.erp.achats;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.achats.application.AchatsSecurityService;
import com.sodepa.erp.achats.application.AchatsService;
import com.sodepa.erp.achats.infrastructure.adapter.budget.SuiviBudgetAchats;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationExpressionBesoin;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationFournisseur;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationMarcheDossier;
import com.sodepa.erp.achats.infrastructure.adapter.regles.RegleCreationPvReception;
import com.sodepa.erp.achats.infrastructure.entities.EtatVisaBesoin;
import com.sodepa.erp.achats.infrastructure.entities.ExpressionBesoinEntity;
import com.sodepa.erp.achats.infrastructure.entities.FournisseurEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheDossierEntity;
import com.sodepa.erp.achats.infrastructure.entities.MarcheReceptionPvEntity;
import com.sodepa.erp.achats.infrastructure.entities.ResultatConformitePv;
import com.sodepa.erp.achats.infrastructure.entities.StatutMarcheDossier;
import com.sodepa.erp.achats.presentation.requests.CreerExpressionBesoinRequest;
import com.sodepa.erp.achats.presentation.requests.CreerMarcheDossierRequest;
import com.sodepa.erp.achats.presentation.requests.EnregistrerPvReceptionRequest;
import com.sodepa.erp.budgetaire.anomalie.application.inputs.ListerAnomaliesInput;
import com.sodepa.erp.budgetaire.anomalie.infrastructure.adapter.AnomalieAdapter;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PropositionEngagementAdapter;
import com.sodepa.erp.budgetaire.liquidation.application.FactureRecue;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.LiquiderInput;
import com.sodepa.erp.budgetaire.liquidation.application.inputs.ListerLiquidationsInput;
import com.sodepa.erp.budgetaire.liquidation.application.outputs.LiquidationOutput;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.LiquidationAdapter;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.adapter.PropositionLiquidation;
import com.sodepa.erp.budgetaire.liquidation.infrastructure.entities.EtatLiquidation;
import com.sodepa.erp.budgetaire.paiement.application.inputs.ConstaterPaiementInput;
import com.sodepa.erp.budgetaire.paiement.infrastructure.adapter.PaiementAdapter;
import com.sodepa.erp.budgetaire.paiement.infrastructure.entities.ModePaiement;
import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.comptabilite.generale.application.inputs.ValidateOrRejectSubmissionInput;
import com.sodepa.erp.configuration.parametres.application.ParametreConfigurationService;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.MakerCheckerOutput;
import com.sodepa.erp.share.MakerCheckerRequestEntity;
import com.sodepa.erp.share.doublons.CreationContesteeException;
import com.sodepa.erp.user.application.outputs.UserRecordSmartOutput;
import com.sodepa.erp.utils.MakerCheckerEntityName;
import com.sodepa.erp.utils.MakerCheckerStatus;
import com.sodepa.erp.workflow.application.WorkflowSnapshotMerger;
import com.sodepa.erp.workflow.application.WorkflowStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/** Un achat suivi par le budget, de la demande au paiement (US-BUD-241 et 242). */
@Import({AchatsEtBudgetIntegrationTest.Json.class, AchatsService.class, SuiviBudgetAchats.class, RegleCreationFournisseur.class, RegleCreationExpressionBesoin.class,
        RegleCreationMarcheDossier.class, RegleCreationPvReception.class})
class AchatsEtBudgetIntegrationTest extends AvecEngagements {

    @TestConfiguration(proxyBeanMethods = false)
    static class Json {
        @Bean
        ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules();
        }
    }

    @MockitoBean private AchatsSecurityService securite;
    @MockitoBean private ParametreConfigurationService configuration;
    @MockitoBean private WorkflowStateService etats;
    @MockitoBean private WorkflowSnapshotMerger fusion;

    @Autowired private AchatsService achats;
    @Autowired private PropositionEngagementAdapter propositions;
    @Autowired private PropositionLiquidation propositionLiquidation;
    @Autowired private LiquidationAdapter liquidations;
    @Autowired private PaiementAdapter paiements;
    @Autowired private AnnulationEngagementAdapter annulations;
    @Autowired private AnomalieAdapter anomalies;
    @Autowired private DocumentGedRepository documents;

    private UUID fournisseur;

    @BeforeEach
    void preparerLesAchats() {
        when(securite.getUtilsService()).thenReturn(utilsService);
        when(securite.getCurrentUserData()).thenAnswer(i -> utilsService.getCurrentUserData());
        when(securite.getCurrentUserUnite()).thenReturn(Optional.empty());
        when(minioService.uploadFile(any(), anyString())).thenAnswer(i -> i.getArgument(1));
        when(workflowService.findById(any(), any())).thenAnswer(i -> {
            MakerCheckerRequestEntity d = demandeRepository.findById(i.getArgument(0)).orElseThrow();
            return new MakerCheckerOutput(d.getId(), d.getEntityName(), d.getEntityPk(),
                    new UserRecordSmartOutput(UUID.fromString(d.getMakerId()), "Auteur", "-", true), null, d.getStatus(),
                    d.getPayload(), null, d.getCreatedAt(), null, d.getExpiredAt(), d.getCheckerOperationType(), null);
        });
        fournisseur = UUID.randomUUID();
        em.persistAndFlush(FournisseurEntity.builder().id(fournisseur).code("FRN-IT-1")
                .raisonSociale("Etablissements Vetcam").regimeFiscal("REEL").agreeSodepa(true).actif(true)
                .dateAgrement(LocalDate.of(2026, 1, 1)).build());
    }

    // ─── Gestes ─────────────────────────────────────────────────────────────

    private UUID besoin(UUID ligne, long montant) {
        connecteEnUnite(directeur);
        UUID id = achats.creerExpressionBesoin(demande(ligne, montant)).getId();
        accepter(id, achats::validateOrRejectExpressionBesoin);
        return id;
    }

    private CreerExpressionBesoinRequest demande(UUID ligne, long montant) {
        return CreerExpressionBesoinRequest.builder().uniteOrganisationnelleId(jeu.ndokayo).structureNom("Ranch")
                .motif("Vaccins de la campagne").ligneBudgetaireId(ligne)
                .lignes(List.of(CreerExpressionBesoinRequest.LigneExpressionBesoinRequest.builder()
                        .designation("Vaccin anti-aphteux").quantite(BigDecimal.ONE)
                        .prixUnitaireEstime(BigDecimal.valueOf(montant)).build())).build();
    }

    private UUID dossier(UUID besoin, long montant) {
        connecte(CHEF_BUDGET);
        UUID id = achats.creerDossier(CreerMarcheDossierRequest.builder().expressionBesoinId(besoin)
                .fournisseurId(fournisseur).objet("Vaccins " + montant).lignes(List.of(
                        CreerMarcheDossierRequest.LigneMarcheDossierRequest.builder().designation("Vaccin anti-aphteux")
                                .quantite(BigDecimal.ONE).prixUnitaireHt(BigDecimal.valueOf(montant))
                                .tauxTva(BigDecimal.ZERO).build())).build()).getId();
        accepter(id, achats::validateOrRejectMarcheDossier);
        return id;
    }

    private void attribuer(UUID dossier) {
        connecte(CHEF_BUDGET);
        achats.engagerBudget(dossier, null);
        accepter(dossier, achats::validateOrRejectMarcheDossier);
    }

    /** Valide la demande en attente sur cet objet, au nom d'une autre personne que son auteur. */
    private void accepter(UUID objet, Consumer<ValidateOrRejectSubmissionInput> decision) {
        em.flush();
        MakerCheckerRequestEntity demande = demandeRepository.findAll().stream()
                .filter(d -> d.getEntityPk().equals(objet.toString()) && d.getStatus() == MakerCheckerStatus.PENDING)
                .findFirst().orElseThrow();
        connecte(VALIDATEUR);
        decision.accept(new ValidateOrRejectSubmissionInput(demande.getId(), MakerCheckerStatus.ACCEPTED, null,
                demande.getCheckerOperationType()));
    }

    private ExpressionBesoinEntity lire(UUID besoin) {
        em.flush();
        return em.find(ExpressionBesoinEntity.class, besoin);
    }

    private MarcheDossierEntity lireDossier(UUID dossier) {
        em.flush();
        return em.find(MarcheDossierEntity.class, dossier);
    }

    private void viser(UUID besoin) {
        connecteEnUnite(csafc);
        visas.viser(lire(besoin).getVisaId());
    }

    /** Demande visée pour 2 400 000, commande attribuée à 2 300 000, bon établi. */
    private UUID bonDe(UUID dossier) {
        connecteEnUnite(csafc);
        UUID proposition = propositions.propositions().getFirst().id();
        return engagements.etablir(new EtablirEngagementInput(null, null, null, null, null, null, null, null, null, null,
                proposition, null)).engagement().id();
    }

    private UUID attribue() {
        UUID besoin = besoin(vaccins, 2_400_000L);
        viser(besoin);
        UUID dossier = dossier(besoin, 2_300_000L);
        attribuer(dossier);
        return dossier;
    }

    // ─── US-BUD-241 ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("US-BUD-241 — Demande d'acquisition")
    class Demande {

        @Test
        @DisplayName("Approuvée, la demande est « à viser » ; seul le service du budget la rend « visée »")
        void aViserPuisVisee() {
            UUID besoin = besoin(vaccins, 2_400_000L);

            assertThat(lire(besoin)).satisfies(b -> {
                assertThat(b.etatDuVisa()).isEqualTo(EtatVisaBesoin.A_VISER);
                assertThat(b.getLigneBudgetaireImputation()).contains(" × ");
            });
            assertThat(situation(vaccins).misDeCote()).isZero();
            assertThatThrownBy(() -> dossier(besoin, 2_300_000L)).isInstanceOf(CreationContesteeException.class);

            viser(besoin);

            assertThat(lire(besoin).etatDuVisa()).isEqualTo(EtatVisaBesoin.VISE);
            assertThat(lire(besoin).getVisaNumero()).startsWith("VB-2027-");
            assertThat(situation(vaccins).misDeCote()).isEqualTo(2_400_000L);
            assertThat(messagesPour(directeur)).as("le demandeur est prévenu").isNotEmpty();
        }

        @Test
        @DisplayName("Sans ligne choisie : approuvée, sans visa ; la ligne se choisit ensuite")
        void sansLigne() {
            UUID besoin = besoin(null, 400_000L);
            assertThat(lire(besoin).etatDuVisa()).isEqualTo(EtatVisaBesoin.NON_DEMANDE);
            assertThat(lire(besoin).getVisaMotif()).contains("ligne budgétaire");
            assertThatThrownBy(() -> achats.demanderVisa(besoin, null)).satisfies(refus("VISA_IMPOSSIBLE"));

            assertThat(achats.demanderVisa(besoin, suivi).getVisaBudgetaire()).isEqualTo(EtatVisaBesoin.A_VISER);
        }

        @Test
        @DisplayName("Refusée, elle garde le motif et peut viser une autre ligne")
        void refusee() {
            UUID besoin = besoin(vaccins, 400_000L);
            connecteEnUnite(csafc);
            visas.refuser(new DecisionVisaInput(lire(besoin).getVisaId(), "Hors programme"));

            assertThat(lire(besoin)).satisfies(b -> {
                assertThat(b.etatDuVisa()).isEqualTo(EtatVisaBesoin.REFUSE);
                assertThat(b.getVisaMotif()).isEqualTo("Hors programme");
            });
            achats.demanderVisa(besoin, suivi);
            viser(besoin);
            assertThat(situation(suivi).misDeCote()).isEqualTo(400_000L);
        }

        @Test
        @DisplayName("Montant modifié après le visa : le crédit est rendu et un nouveau visa est demandé")
        void modifiee() {
            UUID besoin = besoin(vaccins, 400_000L);
            viser(besoin);
            connecteEnUnite(directeur);
            achats.modifierExpressionBesoin(besoin, demande(vaccins, 900_000L));
            assertThat(situation(vaccins).misDeCote()).as("inchangé tant que la modification attend").isEqualTo(400_000L);

            accepter(besoin, achats::validateOrRejectExpressionBesoin);

            assertThat(situation(vaccins).misDeCote()).isZero();
            assertThat(lire(besoin).etatDuVisa()).isEqualTo(EtatVisaBesoin.A_VISER);
            viser(besoin);
            assertThat(situation(vaccins).misDeCote()).isEqualTo(900_000L);
        }

        @Test
        @DisplayName("Ligne changée directement par une étape de circuit : le visa ne vaut plus")
        void changeeSansVisa() {
            UUID besoin = besoin(vaccins, 400_000L);
            viser(besoin);
            lire(besoin).setLigneBudgetaireId(suivi);

            assertThat(lire(besoin).etatDuVisa()).isEqualTo(EtatVisaBesoin.NON_DEMANDE);
            achats.demanderVisa(besoin, null);
            assertThat(situation(vaccins).misDeCote()).isZero();
        }
    }

    // ─── US-BUD-242 ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("US-BUD-242 — Attribution et réception")
    class Attribution {

        @Test
        @DisplayName("Visée 2 400 000, attribuée 2 300 000 : un bon de 2 300 000 est proposé, lié au dossier")
        void duDossierAuBon() {
            UUID dossier = attribue();
            assertThat(lireDossier(dossier).getStatut()).isEqualTo(StatutMarcheDossier.ATTRIBUE);
            assertThatThrownBy(() -> achats.notifierFournisseur(dossier, null, null)).satisfies(refus("ENGAGEMENT_NON_SIGNE"));

            connecteEnUnite(csafc);
            assertThat(messagesPour(csafc)).anySatisfy(m -> assertThat(m.titre()).isEqualTo("Engagement à établir"));
            assertThat(propositions.propositions()).singleElement().satisfies(p -> {
                assertThat(p.imputation().montant()).isEqualTo(2_300_000L);
                assertThat(p.beneficiaire()).isEqualTo("Etablissements Vetcam");
                assertThat(p.reference()).isEqualTo(lireDossier(dossier).getNumeroDossier());
            });
            assertThatThrownBy(() -> depuisVisa(lireDossier(dossier).getExpressionBesoin().getVisaId(), vaccins,
                    2_300_000L)).satisfies(refus("COMMANDE_A_ATTRIBUER"));

            UUID bon = bonDe(dossier);

            assertThat(propositions.propositions()).isEmpty();
            assertThat(situation(vaccins)).satisfies(s -> {
                assertThat(s.engage()).isEqualTo(2_300_000L);
                assertThat(s.misDeCote()).isZero();
            });
            signerEnUnite(bon);
            assertThat(lireDossier(dossier)).satisfies(d -> {
                assertThat(d.getStatut()).isEqualTo(StatutMarcheDossier.ENGAGE_BUDGET);
                assertThat(d.getEngagementId()).isEqualTo(bon);
                assertThat(d.getEngagementNumero()).startsWith("BE-2027-");
            });
            connecte(CHEF_BUDGET);
            achats.notifierFournisseur(dossier, LocalDate.of(2026, 12, 1), 30);
            accepter(dossier, achats::validateOrRejectMarcheDossier);
            assertThat(lireDossier(dossier)).satisfies(d -> {
                assertThat(d.getStatut()).isEqualTo(StatutMarcheDossier.NOTIFIE);
                assertThat(d.getDateLimiteLivraison()).isEqualTo(LocalDate.of(2026, 12, 31));
            });
        }

        @Test
        @DisplayName("Les factures proforma s'archivent dans la GED et partent en validation")
        void proformas() {
            UUID besoin = besoin(vaccins, 2_400_000L);
            viser(besoin);
            UUID dossier = dossier(besoin, 2_300_000L);
            connecte(CHEF_BUDGET);

            achats.enregistrerProformas(dossier, 3, pdf("proforma"));
            em.flush();

            assertThat(documents.findAll()).anySatisfy(d -> {
                assertThat(d.getEntiteId()).isEqualTo(dossier);
                assertThat(d.getTypeEntite()).isEqualTo("MARCHE_DOSSIER");
            });
        }

        @Test
        @DisplayName("Réception et facture : proposée à l'ordonnateur, liquidée, puis soldée au paiement")
        void deLaReceptionAuPaiement() {
            UUID dossier = attribue();
            UUID bon = bonDe(dossier);
            String numero = signerEnUnite(bon).engagement().numero();
            UUID pv = receptionner(dossier, "F-2027-88", 2_300_000L);

            FactureRecue facture = evenements.stream(FactureRecue.class).findFirst().orElseThrow();
            propositionLiquidation.proposer(facture);
            propositionLiquidation.proposer(facture);

            assertThat(messagesPour(directeur)).anySatisfy(m -> assertThat(m.titre()).isEqualTo("Facture à liquider"));
            connecteEnUnite(directeur);
            LiquidationOutput aLiquider = liquidations.lister(new ListerLiquidationsInput(EtatLiquidation.PROPOSEE, bon,
                    false, false, null, PageRequest.of(0, 5))).content().getFirst();
            assertThat(aLiquider.montantFacture()).isEqualTo(2_300_000L);
            assertThat(em.find(MarcheReceptionPvEntity.class, pv).isLiquidationValidee()).isFalse();

            liquidations.liquider(new LiquiderInput(bon, aLiquider.id(), null, null, null, false, null,
                    Map.of(TypePiece.FACTURE, pdf("facture"), TypePiece.SERVICE_FAIT, pdf("sf"),
                            TypePiece.PV_RECEPTION, pdf("pv"))));

            assertThat(em.find(MarcheReceptionPvEntity.class, pv).isLiquidationValidee()).isTrue();
            assertThat(lireDossier(dossier).getStatut()).isEqualTo(StatutMarcheDossier.LIQUIDE);
            assertThatThrownBy(() -> achats.liquiderFacture(pv, "F-2027-88", BigDecimal.TEN))
                    .satisfies(refus("FACTURE_DEJA_LIQUIDEE"));

            // Le port de la Trésorerie ouvre sa transaction : il ne verrait pas ce jeu, jamais validé.
            paiements.constater(new ConstaterPaiementInput("P-1", numero, 2_300_000L, LocalDate.of(2026, 11, 30),
                    ModePaiement.VIREMENT, "VIR-1")).exigerConstate();
            assertThat(lireDossier(dossier).getStatut()).isEqualTo(StatutMarcheDossier.SOLDE);
        }

        private UUID receptionner(UUID dossier, String facture, long montant) {
            connecte(CHEF_BUDGET);
            achats.enregistrerPvReception(EnregistrerPvReceptionRequest.builder().dossierId(dossier)
                    .dateReception(LocalDate.of(2026, 11, 29)).lieuReception("Ndokayo")
                    .resultatConformite(ResultatConformitePv.CONFORME_SANS_RESERVE).numeroFactureDefinitive(facture)
                    .montantFactureLiquide(BigDecimal.valueOf(montant)).fichierPv(pdf("pv")).build());
            em.flush();
            UUID pv = UUID.fromString(demandeRepository.findAll().stream()
                    .filter(d -> d.getEntityName() == MakerCheckerEntityName.MARCHE_RECEPTION_PV).findFirst().orElseThrow()
                    .getEntityPk());
            accepter(pv, achats::validateOrRejectPvReception);
            em.flush();
            return pv;
        }

        @Test
        @DisplayName("Facture sans bon signé : l'achat reste enregistré, le chef du budget voit l'anomalie")
        void factureSansBon() {
            UUID dossier = attribue();
            receptionner(dossier, "F-9", 100_000L);

            propositionLiquidation.proposer(evenements.stream(FactureRecue.class).findFirst().orElseThrow());

            assertThat(anomalies.lister(new ListerAnomaliesInput(null, PageRequest.of(0, 5))).content()).singleElement()
                    .satisfies(a -> assertThat(a.message()).contains("F-9", "aucun bon d'engagement signé"));
        }

        @Test
        @DisplayName("Bon annulé : le dossier revient « attribué » et la dépense est de nouveau à engager")
        void bonAnnule() {
            UUID dossier = attribue();
            UUID bon = bonDe(dossier);
            connecteEnUnite(directeur);
            annulations.annuler(new MotifEngagementInput(bon, "Erreur de bénéficiaire"));

            assertThat(lireDossier(dossier).getStatut()).isEqualTo(StatutMarcheDossier.ATTRIBUE);
            assertThat(bonDe(dossier)).isNotEqualTo(bon);
        }

        @Test
        @DisplayName("Sans besoin visé : bon de commande refusé ; une demande attribuée ne change plus")
        void garde() {
            UUID sansBesoin = dossier(null, 900_000L);
            assertThatThrownBy(() -> achats.engagerBudget(sansBesoin, vaccins)).satisfies(refus("VISA_BUDGETAIRE_REQUIS"));
            UUID direct = dossier(null, 60_000L);
            assertThatThrownBy(() -> achats.engagerBudget(direct, vaccins)).satisfies(refus("ACHAT_PAR_CAISSE_B"));

            UUID dossier = attribue();
            assertThatThrownBy(() -> achats.engagerBudget(dossier, null)).satisfies(refus("DOSSIER_DEJA_ATTRIBUE"));
            UUID besoin = lireDossier(dossier).getExpressionBesoin().getId();
            assertThatThrownBy(() -> achats.modifierExpressionBesoin(besoin, demande(suivi, 1_000L)))
                    .satisfies(refus("BESOIN_DEJA_ATTRIBUE"));
        }

        @Test
        @DisplayName("Marché sans demande : engagé sur la ligne choisie, sans visa préalable")
        void marche() {
            UUID grande = jeu.ligne(jeu.campagneVaccination, jeu.produitsVeterinaires, 60_000_000L);
            ouvrir(grande, 60_000_000L);
            UUID dossier = dossier(null, 52_000_000L);
            connecte(CHEF_BUDGET);
            assertThatThrownBy(() -> achats.engagerBudget(dossier, null)).satisfies(refus("LIGNE_BUDGETAIRE_OBLIGATOIRE"));
            achats.engagerBudget(dossier, grande);
            accepter(dossier, achats::validateOrRejectMarcheDossier);

            connecteEnUnite(csafc);
            EngagementDetailOutput bon = engagements.etablir(new EtablirEngagementInput(null, null, null, null, null, null,
                    null, null, null, null, propositions.propositions().getFirst().id(), pdf("contrat")));
            assertThat(bon.engagement().montant()).isEqualTo(52_000_000L);
            assertThat(situation(grande).engage()).isEqualTo(52_000_000L);
        }
    }
}
