package com.sodepa.erp.budgetaire.engagement;

import com.sodepa.erp.budgetaire.commun.ChangerEtatInput;
import com.sodepa.erp.budgetaire.commun.DeciderDemandeInput;
import com.sodepa.erp.budgetaire.depense.DepenseIntegrationTest;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.AjouterPointControleInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.CorrigerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerEngagementsInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RegleEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.RepriseInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.ControleOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.PieceExigeeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RegleEngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.RepriseOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.PointControleAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.CircuitSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.SupportCommande;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.parametre.application.TrancheAchat;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.share.SubmissionOutput;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.MakerCheckerStatus;
import org.assertj.core.api.ThrowingConsumer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** US-BUD-203, 204, 205, 206 et 212 : établir un bon d'engagement et préparer son dossier, sur PostgreSQL. */
@DisplayName("US-BUD-203 à 206, 212 — établir un bon d'engagement")
class EngagementIntegrationTest extends AvecEngagements {

    @Autowired private PointControleAdapter points;
    @Autowired private AnnulationEngagementAdapter annulations;

    @Nested
    @DisplayName("À partir d'un visa")
    class DepuisUnVisa {

        @Test
        @DisplayName("Offre inférieure : la mise de côté est consommée, 100 000 redeviennent disponibles")
        void offreInferieure() {
            VisaOutput visa = visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L);

            EngagementDetailOutput be = depuisVisa(visa.id(), vaccins, 2_300_000L);

            SituationLigne s = situation(vaccins);
            assertThat(s.misDeCote()).isZero();
            assertThat(s.engage()).isEqualTo(2_300_000L);
            assertThat(s.disponible()).isEqualTo(7_700_000L);
            assertThat(be.engagement().numero()).isEqualTo("BE-2027-IT_NDOKAYO-0001");
            assertThat(be.engagement().etat()).isEqualTo(EtatEngagement.ETABLI);
            assertThat(be.engagement().objet()).as("objet du visa").isEqualTo("Achat de vaccins");
            assertThat(visas.consulter(visa.id())).satisfies(v -> {
                assertThat(v.etat()).isEqualTo(EtatVisa.CONSOMME);
                assertThat(v.engagementId()).isEqualTo(be.engagement().id());
            });
        }

        @Test
        @DisplayName("Offre supérieure : l'écart se prend sur le disponible ; le bon suivant a le numéro suivant")
        void offreSuperieure() {
            depuisVisa(visee(TypeDepense.ACQUISITION, suivi, 200_000L).id(), suivi, 200_000L);
            EngagementDetailOutput be = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L).id(), vaccins,
                    2_600_000L);

            assertThat(situation(vaccins).engage()).isEqualTo(2_600_000L);
            assertThat(situation(vaccins).disponible()).isEqualTo(7_400_000L);
            assertThat(be.engagement().numero()).endsWith("-0002");
        }

        @Test
        @DisplayName("Offre supérieure sans crédit : 409, il manque 300 000")
        void creditInsuffisant() {
            VisaOutput visa = visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L);
            visee(TypeDepense.ACQUISITION, vaccins, 7_300_000L);
            connecteEnUnite(csafc);

            assertThatThrownBy(() -> depuisVisa(visa.id(), vaccins, 3_000_000L)).satisfies(refus("CREDIT_INSUFFISANT"))
                    .satisfies(e -> assertThat(compact(e.getMessage())).contains("ilmanque300000FCFA"));
            assertThat(situation(vaccins).misDeCote()).isEqualTo(9_700_000L);
        }

        @Test
        @DisplayName("Une ligne que le visa n'atteste pas, ou un visa pas encore accordé, sont refusés")
        void horsVisa() {
            VisaOutput visa = visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L);
            assertThatThrownBy(() -> depuisVisa(visa.id(), suivi, 1_000L)).satisfies(refus("LIGNE_HORS_VISA"));

            connecteEnUnite(directeur);
            VisaOutput demande = visas.demander(new DemanderVisaInput(TypeDepense.ACQUISITION, "DA-9", "Seringues",
                    null, sur(vaccins, 100_000L), pdf("da")));
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> depuisVisa(demande.id(), vaccins, 1_000L)).satisfies(refus("ETAT_VISA"));
        }

        @Test
        @DisplayName("Bon annulé : son visa resert au bon qui le remplace, sur le disponible")
        void remplacement() {
            VisaOutput visa = visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L);
            UUID premier = depuisVisa(visa.id(), vaccins, 2_300_000L).engagement().id();
            assertThatThrownBy(() -> depuisVisa(visa.id(), vaccins, 2_500_000L)).satisfies(refus("ETAT_VISA"));

            annulations.annuler(new MotifEngagementInput(premier, "Erreur de montant"));
            EngagementDetailOutput second = depuisVisa(visa.id(), vaccins, 2_500_000L);

            assertThat(situation(vaccins).engage()).isEqualTo(2_500_000L);
            assertThat(visas.consulter(visa.id()).engagementId()).isEqualTo(second.engagement().id());
        }
    }

    @Nested
    @DisplayName("Sans visa préalable")
    class SansVisa {

        @Test
        @DisplayName("Bail sur deux lignes : une seule opération, les deux lignes engagées, ou aucune")
        void bailSurDeuxLignes() {
            connecteEnUnite(csafc);
            EngagementDetailOutput be = direct(TypeDepense.CONTRAT, List.of(new ImputationLigne(vaccins, 4_000_000L),
                    new ImputationLigne(suivi, 2_000_000L)));

            assertThat(situation(vaccins).engage()).isEqualTo(4_000_000L);
            assertThat(situation(suivi).engage()).isEqualTo(2_000_000L);
            assertThat(be.engagement().montant()).isEqualTo(6_000_000L);
            assertThat(be.pieces()).extracting(PieceOutput::type).containsExactly("CONTRAT");
            assertThatThrownBy(() -> direct(TypeDepense.CONTRAT, List.of(new ImputationLigne(vaccins, 1_000_000L),
                    new ImputationLigne(suivi, 600_000L)))).satisfies(refus("CREDIT_INSUFFISANT"));
            assertThat(situation(vaccins).engage()).as("aucune ligne n'est engagée").isEqualTo(4_000_000L);
        }

        @Test
        @DisplayName("Même pièce et même montant : double saisie refusée ; une autre échéance ou un bon annulé laisse passer")
        void pieceEngageeDeuxFois() {
            connecteEnUnite(csafc);
            UUID premier = bail("BAIL-2027-01", 400_000L);

            assertThatThrownBy(() -> bail("bail-2027-01", 400_000L)).satisfies(refus("PIECE_DEJA_ENGAGEE"));
            assertThat(situation(vaccins).engage()).isEqualTo(400_000L);

            bail("BAIL-2027-01 / mars", 400_000L);
            annulations.annuler(new MotifEngagementInput(premier, "Erreur"));
            bail("BAIL-2027-01", 400_000L);
            assertThat(situation(vaccins).engage()).isEqualTo(800_000L);
        }

        private UUID bail(String reference, long montant) {
            return engagements.etablir(new EtablirEngagementInput(null, TypeDepense.CONTRAT, reference, "Loyer",
                    "Bailleur", null, sur(vaccins, montant), null, null, null, null, pdf("bail"))).engagement().id();
        }

        @Test
        @DisplayName("Pièce d'origine obligatoire ; une acquisition ou une mission passe par son visa")
        void refus() {
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> engagements.etablir(new EtablirEngagementInput(null, TypeDepense.CONTRAT, "BAIL-3",
                    "Loyer", "Bailleur", null, sur(vaccins, 1_000L), null, null, null, null, null)))
                    .satisfies(refus("PIECE_OBLIGATOIRE"));
            assertThatThrownBy(() -> direct(TypeDepense.ACQUISITION, sur(vaccins, 1_000L)))
                    .satisfies(refus("VISA_OBLIGATOIRE"));
            assertThatThrownBy(() -> direct(TypeDepense.PAIE, sur(vaccins, 1_000L))).satisfies(refus("TYPE_RESERVE"));
        }

        private ThrowingConsumer<Throwable> refus(String code) {
            return DepenseIntegrationTest.refus(code);
        }
    }

    @Nested
    @DisplayName("Tranche, support et pièces")
    class Regles {

        @ParameterizedTest(name = "{0} FCFA : {1}, {2}")
        @CsvSource({"60000,SANS_COMMANDE,AUCUN,UNITE", "300000,TROIS_PRO_FORMA,BON_ENGAGEMENT,UNITE",
                "2300000,BON_COMMANDE,BON_COMMANDE,UNITE", "20000000,LETTRE_COMMANDE,LETTRE_COMMANDE,DIRECTION_GENERALE",
                "80000000,MARCHE,MARCHE,DIRECTION_GENERALE"})
        void selonLeMontant(long montant, TrancheAchat tranche, SupportCommande support, CircuitSignature circuit) {
            RegleEngagementOutput regle = engagements.regle(new RegleEngagementInput(TypeDepense.ACQUISITION,
                    jeu.structureNdokayo, montant));

            assertThat(regle.tranche()).isEqualTo(tranche);
            assertThat(regle.support()).isEqualTo(support);
            assertThat(regle.circuit()).as("lettres commandes et marchés vont à la Direction Générale").isEqualTo(circuit);
        }

        @Test
        @DisplayName("Acquisition de 2,3 M à la Direction Générale : les six pièces, dont trois pro forma et le comité")
        void piecesALaDirection() {
            placerSousLeDg();

            RegleEngagementOutput regle = engagements.regle(new RegleEngagementInput(TypeDepense.ACQUISITION,
                    jeu.structureNdokayo, 2_300_000L));

            assertThat(regle.etapes()).containsExactly(EtapeSignature.SDFBM, EtapeSignature.DAF, EtapeSignature.DG);
            assertThat(regle.pieces()).extracting(PieceExigeeOutput::type, PieceExigeeOutput::nombre).containsExactly(
                    tuple(TypePiece.EXPRESSION_BESOIN, 1), tuple(TypePiece.ATTESTATION_CARENCE, 1),
                    tuple(TypePiece.DEMANDE_ACQUISITION, 1), tuple(TypePiece.PRO_FORMA, 3),
                    tuple(TypePiece.RAPPORT_COMITE_SELECTION, 1), tuple(TypePiece.DOSSIER_FISCAL, 1));
        }

        @Test
        @DisplayName("Une pièce ou un contrôle manque : pas de signature ; tout y est : le bon part, le contrôle est tracé")
        void dossierIncomplet() {
            UUID id = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L).id(), vaccins, 2_300_000L)
                    .engagement().id();
            assertThatThrownBy(() -> engagements.transmettre(id)).satisfies(refus("DOSSIER_INCOMPLET"))
                    .hasMessageContaining("Pièce manquante : Facture pro forma (0 sur 3)")
                    .hasMessageContaining("Point à contrôler : Régularité du dossier fiscal");
            assertThat(engagements.consulter(id).piecesExigees()).filteredOn(p -> p.type() == TypePiece.DEMANDE_ACQUISITION)
                    .as("la demande est attestée par son visa").allMatch(p -> !p.manque());

            EngagementDetailOutput pret = completer(id);

            assertThat(pret.obstacles()).isEmpty();
            assertThat(pret.controles()).hasSize(6).allSatisfy(c -> {
                assertThat(c.controleParNom()).isEqualTo("Awa Csafc");
                assertThat(c.controleLe()).isEqualTo(MAINTENANT);
            });
            assertThat(engagements.transmettre(id).engagement().etape()).isEqualTo(EtapeSignature.DUO);
            assertThatThrownBy(() -> engagements.corriger(new CorrigerEngagementInput(id, "Autre", "Autre", null)))
                    .satisfies(refus("ETAT_ENGAGEMENT"));
        }

        @Test
        @DisplayName("Un point ajouté à la liste des missions, une fois validé, figure sur les bons de mission suivants")
        void listeParametrable() {
            UUID avant = depuisVisa(visee(TypeDepense.MISSION, suivi, 100_000L).id(), suivi, 100_000L).engagement().id();
            connecte(CHEF_BUDGET);
            SubmissionOutput demande = points.initAjouter(new AjouterPointControleInput(TypeDepense.MISSION,
                    "Dates de mission compatibles avec les congés"));
            assertThatThrownBy(() -> points.decider(new DeciderDemandeInput(demande.requestId(),
                    MakerCheckerStatus.ACCEPTED, null))).satisfies(refus("VALIDATEUR_EST_AUTEUR"));
            connecte(VALIDATEUR);
            assertThat(points.demandesEnAttente(PageRequest.of(0, 10)).content()).singleElement()
                    .satisfies(d -> assertThat(d.proposition().libelle()).startsWith("Dates de mission"));
            points.decider(new DeciderDemandeInput(demande.requestId(), MakerCheckerStatus.ACCEPTED, null));

            EngagementDetailOutput apres = depuisVisa(visee(TypeDepense.MISSION, suivi, 100_000L).id(), suivi, 100_000L);

            assertThat(apres.controles()).extracting(ControleOutput::libelle)
                    .last().isEqualTo("Dates de mission compatibles avec les congés");
            assertThat(engagements.consulter(avant).controles()).hasSize(3);
            connecte(CHEF_BUDGET);
            SubmissionOutput retrait = points.initRetirer(new ChangerEtatInput(demande.entityId(), "Inutile"));
            connecte(VALIDATEUR);
            points.decider(new DeciderDemandeInput(retrait.requestId(), MakerCheckerStatus.ACCEPTED, null));
            assertThat(points.lister()).filteredOn(p -> p.id().equals(demande.entityId()))
                    .singleElement().satisfies(p -> assertThat(p.actif()).isFalse());
        }
    }

    @Nested
    @DisplayName("Marché sur deux exercices")
    class Marche {

        private UUID equipement;

        @BeforeEach
        void ligneDEquipement() {
            equipement = jeu.ligne(jeu.campagneVaccination, jeu.produitsVeterinaires, 90_000_000L);
            ouvrir(equipement, 90_000_000L);
            connecte(AGENT_SB);
        }

        private EngagementDetailOutput marche(long tranche, Long contrat, RepriseInput... reprises) {
            return engagements.etablir(new EtablirEngagementInput(null, TypeDepense.MARCHE, "MARCHE-12", "Clôture du ranch",
                    "BTP Adamaoua", null, sur(equipement, tranche), contrat, List.of(reprises), null, null, pdf("marche")));
        }

        @Test
        @DisplayName("80 M dont 50 M en 2027 : le bon engage 50 M, 30 M restent à reprendre en 2028, puis s'engagent")
        void surDeuxExercices() {
            EngagementDetailOutput be = marche(50_000_000L, 80_000_000L, new RepriseInput(2028, 30_000_000L));

            assertThat(situation(equipement).engage()).isEqualTo(50_000_000L);
            assertThat(be.engagement().support()).as("c'est le contrat entier qui fait la tranche")
                    .isEqualTo(SupportCommande.MARCHE);
            assertThat(be.circuit()).isEqualTo(CircuitSignature.DIRECTION_GENERALE);
            RepriseOutput reprise = engagements.reprises(2028).getFirst();
            assertThat(reprise.montant()).isEqualTo(30_000_000L);

            UUID exercice2028 = jeu.ajouterExercice(2028, EtatExercice.EXECUTOIRE);
            UUID suite = jeu.ligneDe(exercice2028, jeu.structureNdokayo, jeu.campagneVaccination,
                    jeu.produitsVeterinaires, 40_000_000L);
            ouvrir(suite, 40_000_000L);
            assertThatThrownBy(() -> reprendre(reprise.id(), suite, 20_000_000L)).satisfies(refus("TRANCHES_DU_MARCHE"));
            EngagementDetailOutput second = reprendre(reprise.id(), suite, 30_000_000L);

            assertThat(second.engagement().numero()).startsWith("BE-2028-");
            assertThat(second.engagement().beneficiaire()).isEqualTo("BTP Adamaoua");
            assertThat(second.pieces()).extracting(PieceOutput::type).containsExactly("CONTRAT");
            assertThat(engagements.reprises(2028)).isEmpty();
            assertThat(situation(suite).engage()).isEqualTo(30_000_000L);
        }

        private EngagementDetailOutput reprendre(UUID reprise, UUID ligne, long montant) {
            return engagements.etablir(new EtablirEngagementInput(null, null, null, null, null, null,
                    sur(ligne, montant), null, null, reprise, null, null));
        }

        @Test
        @DisplayName("Les tranches font le contrat ; sous 15 M, ce n'est ni une lettre commande ni un marché")
        void tranchesIncoherentes() {
            assertThatThrownBy(() -> marche(50_000_000L, 80_000_000L, new RepriseInput(2028, 20_000_000L)))
                    .satisfies(refus("TRANCHES_DU_MARCHE"));
            assertThatThrownBy(() -> marche(50_000_000L, 80_000_000L, new RepriseInput(2027, 30_000_000L)))
                    .satisfies(refus("TRANCHES_DU_MARCHE"));
            assertThatThrownBy(() -> marche(5_000_000L, null)).satisfies(refus("MONTANT_SOUS_LA_LETTRE_COMMANDE"));
        }
    }

    @Test
    @DisplayName("Liste : filtrée par type et par texte, limitée au périmètre")
    void lister() {
        UUID bail = null;
        connecteEnUnite(csafc);
        bail = direct(TypeDepense.CONTRAT, sur(vaccins, 1_000L)).engagement().id();
        direct(TypeDepense.FOIRE, sur(suivi, 2_000L));

        assertThat(lister(TypeDepense.CONTRAT, null)).containsExactly(bail);
        assertThat(lister(null, "foire")).hasSize(1).doesNotContain(bail);
        connecteEnUnite(jeu.compte("Autre", "Personne"));
        assertThat(lister(null, null)).isEmpty();
        UUID vise = bail;
        assertThatThrownBy(() -> engagements.consulter(vise)).isInstanceOf(AccesRefuseException.class);
    }

    private List<UUID> lister(TypeDepense type, String texte) {
        return engagements.lister(new ListerEngagementsInput(null, null, type, null, texte, PageRequest.of(0, 20)))
                .content().stream().map(EngagementOutput::id).toList();
    }

    /** Le ranch devient une structure de la Direction Générale : le DG en est l'ordonnateur. */
    private void placerSousLeDg() {
        UUID poste = jeu.ajouterPoste("POSTE_DG", jeu.ndokayo);
        em.find(StructureBudgetaireEntity.class, jeu.structureNdokayo).setOrdonnateurPosteId(poste);
        em.flush();
    }
}
