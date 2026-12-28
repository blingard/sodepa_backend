package com.sodepa.erp.budgetaire.engagement;

import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.application.outputs.PieceOutput;
import com.sodepa.erp.budgetaire.engagement.application.EngagementSigne;
import com.sodepa.erp.budgetaire.engagement.application.TypePiece;
import com.sodepa.erp.budgetaire.engagement.application.inputs.CorrigerEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.EtablirEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.JoindrePieceInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ListerBonsCommandeInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.MotifEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.inputs.ReduireEngagementInput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.BonCommandeOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementDetailOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.EngagementOutput;
import com.sodepa.erp.budgetaire.engagement.application.outputs.SignatureOutput;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.AnnulationEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.BonCommandeAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.adapter.EditionEngagementAdapter;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.BonCommandeEntity;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.DecisionSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtapeSignature;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatBonCommande;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.engagement.infrastructure.repo.BonCommandeRepository;
import com.sodepa.erp.budgetaire.structure.infrastructure.entities.StructureBudgetaireEntity;
import com.sodepa.erp.ged.infrastructure.repo.DocumentGedRepository;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** US-BUD-207 à 211 et 213 : signer, refuser, éditer, commander, annuler, sur PostgreSQL. */
@DisplayName("US-BUD-207 à 211, 213 — circuit de signature et suites d'un bon d'engagement")
class SignatureEngagementIntegrationTest extends AvecEngagements {

    @Autowired private AnnulationEngagementAdapter annulations;
    @Autowired private BonCommandeAdapter commandes;
    @Autowired private EditionEngagementAdapter editions;
    @Autowired private BonCommandeRepository bonCommandeRepository;
    @Autowired private DocumentGedRepository documentRepository;

    /** Marché du ranch, qui suit le circuit de la Direction Générale ; établi et transmis par le SB. */
    private UUID transmisALaDirection() {
        UUID ligne = jeu.ligne(jeu.campagneVaccination, jeu.produitsVeterinaires, 90_000_000L);
        ouvrir(ligne, 90_000_000L);
        connecte(AGENT_SB);
        UUID id = engagements.etablir(new EtablirEngagementInput(null, TypeDepense.MARCHE, "LC-4", "Tracteur",
                "Tractafric", null, sur(ligne, 20_000_000L), null, null, null, null, pdf("lc"))).engagement().id();
        completer(id);
        engagements.transmettre(id);
        return id;
    }

    private List<UUID> aSigner() {
        return signatures.aSigner().stream().map(EngagementOutput::id).toList();
    }

    @Test
    @DisplayName("SB, SDFBM, DAF puis DG : chacun à son tour, le bon signé garde ses visas et ne se modifie plus")
    void circuitComplet() {
        UUID id = transmisALaDirection();

        connecte(DAF);
        assertThat(aSigner()).as("la DAF ne le voit pas avant la SDFBM").isEmpty();
        assertThatThrownBy(() -> signatures.signer(id)).satisfies(refus("PAS_VOTRE_ETAPE"))
                .hasMessageContaining("Visa SDFBM");
        connecte(SDFBM);
        assertThat(aSigner()).containsExactly(id);
        assertThat(signatures.signer(id).engagement().etape()).isEqualTo(EtapeSignature.DAF);
        assertThat(aSigner()).isEmpty();
        connecte(DAF);
        assertThat(engagements.consulter(id).aDecider()).isTrue();
        signatures.signer(id);
        connecte(DG);
        EngagementDetailOutput signe = signatures.signer(id);

        assertThat(signe.engagement().etat()).isEqualTo(EtatEngagement.SIGNE);
        assertThat(signe.engagement().signeLe()).isEqualTo(MAINTENANT);
        assertThat(signe.signatures()).extracting(SignatureOutput::etape, SignatureOutput::decision).containsExactly(
                tuple(EtapeSignature.SERVICE, DecisionSignature.TRANSMIS), tuple(EtapeSignature.SDFBM, DecisionSignature.VISE),
                tuple(EtapeSignature.DAF, DecisionSignature.VISE), tuple(EtapeSignature.DG, DecisionSignature.SIGNE));
        assertThat(signe.bonCommande()).as("une lettre commande n'a pas de bon de commande").isNull();
        connecte(AGENT_SB);
        assertThatThrownBy(() -> engagements.corriger(new CorrigerEngagementInput(id, "Autre", "Autre", null)))
                .satisfies(refus("ETAT_ENGAGEMENT"));
        assertThat(engagements.joindrePiece(new JoindrePieceInput(id, TypePiece.BON_SIGNE, pdf("scan"))).pieces())
                .extracting(PieceOutput::type).contains("BON_SIGNE");
    }

    @Test
    @DisplayName("Une personne, une étape : l'intérimaire de la SDFBM ne vise pas aussi pour la DAF")
    void unePersonneUneEtape() {
        UUID id = transmisALaDirection();
        pouvoir(Permissions.VISER_BUDGET_ENGAGEMENT_DAF, () -> SDFBM);
        connecte(SDFBM);
        signatures.signer(id);

        assertThat(aSigner()).isEmpty();
        assertThatThrownBy(() -> signatures.signer(id)).satisfies(refus("DEUX_ETAPES_MEME_PERSONNE"));
    }

    @Test
    @DisplayName("Refus de la DAF : le bon revient au SB avec le motif, le crédit reste engagé, le circuit repart du début")
    void refusMotive() {
        UUID id = transmisALaDirection();
        connecte(SDFBM);
        signatures.signer(id);
        connecte(DAF);
        assertThatThrownBy(() -> signatures.refuser(new MotifEngagementInput(id, " "))).satisfies(refus("MOTIF_OBLIGATOIRE"));

        EngagementDetailOutput refuse = signatures.refuser(new MotifEngagementInput(id, "pro forma périmée"));

        assertThat(refuse.engagement().etat()).isEqualTo(EtatEngagement.ETABLI);
        assertThat(refuse.motifRefus()).isEqualTo("pro forma périmée");
        assertThat(situation(refuse.imputations().getFirst().ligneId()).engage()).isEqualTo(20_000_000L);
        assertThat(messagesPour(AGENT_SB)).last().satisfies(m -> assertThat(m.message()).endsWith("pro forma périmée"));
        connecte(AGENT_SB);
        assertThat(engagements.transmettre(id).motifRefus()).isNull();
        assertThat(signerALaDirection(id).engagement().etat()).isEqualTo(EtatEngagement.SIGNE);
    }

    @Nested
    @DisplayName("En unité")
    class EnUnite {

        private UUID bon;

        @BeforeEach
        void bonDeVaccins() {
            bon = depuisVisa(visee(TypeDepense.ACQUISITION, vaccins, 2_400_000L).id(), vaccins, 2_300_000L)
                    .engagement().id();
        }

        @Test
        @DisplayName("Le directeur signe : bon de commande numéroté, transmis aux Marchés avec sa date, échéance à trois mois")
        void signatureDuDirecteur() {
            String marches = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_MARCHES", jeu.ndokayo), "Chef", "Marches");

            EngagementDetailOutput signe = signerEnUnite(bon);

            assertThat(signe.engagement().etat()).isEqualTo(EtatEngagement.SIGNE);
            assertThat(signe.signeParNom()).isEqualTo("Oumarou Directeur");
            assertThat(signe.bonCommande()).satisfies(c -> {
                assertThat(c.numero()).isEqualTo("BC-2027-IT_NDOKAYO-0001");
                assertThat(c.etat()).isEqualTo(EtatBonCommande.TRANSMIS);
                assertThat(c.signeLe()).isEqualTo(LocalDate.of(2026, 11, 30));
                assertThat(c.echeance()).isEqualTo(LocalDate.of(2027, 2, 28));
            });
            assertThat(messagesPour(marches)).singleElement()
                    .satisfies(m -> assertThat(m.message()).contains("signé le 30/11/2026"));
            assertThat(evenements.stream(EngagementSigne.class)).singleElement()
                    .satisfies(e -> assertThat(e.bonCommande()).isEqualTo("BC-2027-IT_NDOKAYO-0001"));
        }

        @Test
        @DisplayName("Le directeur d'une autre unité ne voit pas le bon ; l'auteur ne le signe pas")
        void horsPerimetre() {
            connecteEnUnite(csafc);
            completer(bon);
            engagements.transmettre(bon);
            UUID abattoir = jeu.ajouterStructure("IT_ABATTOIR", "Abattoir de Yaoundé");
            String autre = jeu.titulaire(em.find(StructureBudgetaireEntity.class, abattoir).getOrdonnateurPosteId(),
                    "Autre", "Directeur");
            pouvoir(Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE, SignatureEngagementIntegrationTest.this::connecte);

            connecteEnUnite(autre);
            assertThat(aSigner()).isEmpty();
            assertThatThrownBy(() -> signatures.signer(bon)).isInstanceOf(AccesRefuseException.class);
            connecteEnUnite(csafc);
            assertThat(aSigner()).isEmpty();
            assertThatThrownBy(() -> signatures.signer(bon)).satisfies(refus("SIGNATURE_PAR_SON_AUTEUR"));
        }

        @Test
        @DisplayName("Sous 500 000, aucun bon de commande")
        void pasDeCommande() {
            UUID petit = depuisVisa(visee(TypeDepense.ACQUISITION, suivi, 300_000L).id(), suivi, 300_000L)
                    .engagement().id();
            assertThat(signerEnUnite(petit).bonCommande()).isNull();
        }

        @Test
        @DisplayName("Édition : aperçu « projet » non archivé avant la signature, original archivé une seule fois après")
        void edition() {
            connecteEnUnite(csafc);
            FichierExport projet = editions.editer(bon);
            assertThat(projet.nomFichier()).endsWith("-projet.pdf");
            assertThat(texteDe(projet)).contains("PROJET");
            assertThat(archives()).isZero();

            signerEnUnite(bon);
            FichierExport original = editions.editer(bon);

            assertThat(compact(texteDe(original))).contains("BE-2027-IT_NDOKAYO-0001", "2027", "RanchdeNdokayo",
                    "EtablissementsVetcam", "Achatdevaccins", "2300000", "OumarouDirecteur", "30/11/2026")
                    .doesNotContain("PROJET");
            assertThat(compact(texteDe(editions.editerCommande(bon)))).contains("BC-2027-IT_NDOKAYO-0001",
                    "BE-2027-IT_NDOKAYO-0001", "2300000");
            editions.editer(bon);
            assertThat(archives()).as("le bon et sa commande, archivés une fois chacun").isEqualTo(2);
        }

        private long archives() {
            return documentRepository.findAll().stream().filter(d -> bon.equals(d.getEntiteId())
                    && d.getCategorieDocumentaire().startsWith("BON_")).count();
        }

        private static String texteDe(FichierExport fichier) {
            try (PdfReader lecteur = new PdfReader(fichier.contenu())) {
                return new PdfTextExtractor(lecteur).getTextFromPage(1);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Test
        @DisplayName("Annulation d'un bon signé : désengagé, annulé, toujours consultable ; son auteur ne le fait pas seul")
        void annulation() {
            signerEnUnite(bon);
            connecteEnUnite(csafc);
            assertThatThrownBy(() -> annulations.annuler(new MotifEngagementInput(bon, "x")))
                    .satisfies(refus("ANNULATION_PAR_SON_AUTEUR"));
            connecteEnUnite(directeur);

            EngagementDetailOutput annule = annulations.annuler(new MotifEngagementInput(bon, "Fournisseur défaillant"));

            assertThat(situation(vaccins).engage()).isZero();
            assertThat(situation(vaccins).disponible()).isEqualTo(10_000_000L);
            assertThat(annule.engagement().etat()).isEqualTo(EtatEngagement.ANNULE);
            assertThat(annule.engagement().montant()).as("le montant initial reste lisible").isEqualTo(2_300_000L);
            assertThat(annule.bonCommande().etat()).isEqualTo(EtatBonCommande.ANNULE);
            assertThatThrownBy(() -> annulations.annuler(new MotifEngagementInput(bon, "Encore")))
                    .satisfies(refus("ETAT_ENGAGEMENT"));
        }

        @Test
        @DisplayName("Réduction : 300 000 reviennent, le bon garde 2 000 000 ; tout rendre est une annulation")
        void reduction() {
            connecteEnUnite(directeur);
            assertThatThrownBy(() -> annulations.reduire(new ReduireEngagementInput(bon, sur(vaccins, 1L), "x")))
                    .satisfies(refus("ETAT_ENGAGEMENT"));
            signerEnUnite(bon);

            EngagementDetailOutput reduit = annulations.reduire(new ReduireEngagementInput(bon, sur(vaccins, 300_000L),
                    "Quantité revue"));

            assertThat(situation(vaccins).engage()).isEqualTo(2_000_000L);
            assertThat(reduit.engagement().montantNet()).isEqualTo(2_000_000L);
            assertThat(reduit.engagement().etat()).isEqualTo(EtatEngagement.SIGNE);
            assertThatThrownBy(() -> annulations.reduire(new ReduireEngagementInput(bon, sur(vaccins, 2_000_000L), "x")))
                    .satisfies(refus("REDUCTION_TOTALE"));
        }

        @Test
        @DisplayName("Commande non livrée : mise en demeure après trois mois, annulée après quinze jours, crédit rendu")
        void commandeExpiree() {
            UUID commande = signerEnUnite(bon).bonCommande().id();
            connecte(AGENT_SB);
            assertThatThrownBy(() -> commandes.mettreEnDemeure(commande)).satisfies(refus("BON_COMMANDE_DANS_LES_DELAIS"));
            assertThatThrownBy(() -> commandes.annuler(new MotifEngagementInput(commande, "Non livré")))
                    .satisfies(refus("BON_COMMANDE_NON_ANNULABLE"));

            reculer(commande, c -> c.setEcheance(LocalDate.of(2026, 11, 29)));
            BonCommandeOutput demeure = commandes.mettreEnDemeure(commande);
            assertThat(demeure.echeanceDemeure()).isEqualTo(LocalDate.of(2026, 12, 15));
            assertThatThrownBy(() -> commandes.annuler(new MotifEngagementInput(commande, "Non livré")))
                    .satisfies(refus("BON_COMMANDE_NON_ANNULABLE")).hasMessageContaining("15/12/2026");
            reculer(commande, c -> c.setEcheanceDemeure(LocalDate.of(2026, 11, 29)));
            assertThat(commandes.lister(new ListerBonsCommandeInput(null, PageRequest.of(0, 5))).content())
                    .singleElement().satisfies(c -> assertThat(c.annulable()).isTrue());

            assertThat(commandes.annuler(new MotifEngagementInput(commande, "Non livré")).etat())
                    .isEqualTo(EtatBonCommande.ANNULE);

            assertThat(engagements.consulter(bon).engagement().etat()).isEqualTo(EtatEngagement.ANNULE);
            assertThat(situation(vaccins).disponible()).isEqualTo(10_000_000L);
        }

        private void reculer(UUID commande, Consumer<BonCommandeEntity> changement) {
            BonCommandeEntity c = bonCommandeRepository.findById(commande).orElseThrow();
            changement.accept(c);
            bonCommandeRepository.saveAndFlush(c);
        }
    }

    @Test
    @DisplayName("Foire signée : le dossier part au Service Financier")
    void dossierAuxFinances() {
        String financier = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_FIN", jeu.ndokayo), "Chef", "Financier");
        connecteEnUnite(csafc);
        UUID id = direct(TypeDepense.FOIRE, sur(vaccins, 3_000_000L)).engagement().id();

        EngagementDetailOutput signe = signerEnUnite(id);

        assertThat(situation(vaccins).engage()).isEqualTo(3_000_000L);
        assertThat(signe.transmisFinancesLe()).isEqualTo(MAINTENANT);
        assertThat(messagesPour(financier)).singleElement().satisfies(m -> assertThat(m.titre()).isEqualTo("Dossier à régler"));
    }
}
