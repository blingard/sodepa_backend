package com.sodepa.erp.budgetaire.visa;

import com.sodepa.erp.budgetaire.depense.DepenseIntegrationTest;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.depense.application.TypeDepense;
import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.ligne.application.SituationLigne;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.PieceAViser;
import com.sodepa.erp.budgetaire.visa.application.VisasDesModules.VisaPrononce;
import com.sodepa.erp.budgetaire.visa.application.inputs.DecisionVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.DemanderVisaInput;
import com.sodepa.erp.budgetaire.visa.application.inputs.ListerVisasInput;
import com.sodepa.erp.budgetaire.visa.application.outputs.VisaOutput;
import com.sodepa.erp.budgetaire.visa.infrastructure.adapter.VisaBudgetaireAdapter;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.EtatVisa;
import com.sodepa.erp.budgetaire.visa.infrastructure.entities.UsageVehicule;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.utils.PageRecord;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/** US-BUD-201 et US-BUD-202 : visa, mise de côté, libération, sur PostgreSQL. */
@DisplayName("US-BUD-201, 202 — visa budgétaire et mise de côté")
class VisaBudgetaireIntegrationTest extends DepenseIntegrationTest {

    @Autowired private VisaBudgetaireAdapter visas;

    private int pieces;

    private VisaOutput demander(long montant) {
        return demander("DA-2027-" + ++pieces, montant);
    }

    private VisaOutput demander(String reference, long montant) {
        connecteEnUnite(directeur);
        return visas.demander(new DemanderVisaInput(TypeDepense.ACQUISITION, reference, "Achat de vaccins",
                null, sur(vaccins, montant), pdf("da")));
    }

    @Test
    @DisplayName("Une pièce ne se présente qu'une fois : la seconde demande est refusée tant que la première est en cours")
    void piecePresenteeDeuxFois() {
        VisaOutput premiere = demander("DA-2027-0042", 2_400_000L);

        assertThatThrownBy(() -> demander("da-2027-0042", 2_400_000L)).satisfies(refus("PIECE_DEJA_PRESENTEE"))
                .hasMessageContaining(premiere.numero());
        connecteEnUnite(csafc);
        visas.viser(premiere.id());
        assertThatThrownBy(() -> demander("DA-2027-0042", 2_400_000L)).satisfies(refus("PIECE_DEJA_PRESENTEE"));
        assertThat(situation(vaccins).misDeCote()).isEqualTo(2_400_000L);

        connecteEnUnite(directeur);
        visas.abandonner(new DecisionVisaInput(premiere.id(), "Montant à revoir"));
        assertThat(demander("DA-2027-0042", 2_000_000L).etat()).isEqualTo(EtatVisa.A_VISER);
    }

    @Test
    @DisplayName("Un achat de moins de 100 000 FCFA passe par la caisse B : ni visa, ni bon par achat")
    void achatParLaCaisse() {
        assertThatThrownBy(() -> demander(99_999L)).satisfies(refus("ACHAT_PAR_LA_CAISSE_B"));
        assertThat(demander(100_000L).etat()).isEqualTo(EtatVisa.A_VISER);
    }

    @Test
    @DisplayName("Visa accordé : mis de côté 2,4 M, disponible 7,6 M ; la demande porte son viseur, sa date et le montant")
    void visaAccorde() {
        VisaOutput demande = demander(2_400_000L);
        assertThat(demande.etat()).isEqualTo(EtatVisa.A_VISER);
        assertThat(demande.numero()).isEqualTo("VB-2027-IT_NDOKAYO-0001");
        assertThat(situation(vaccins).misDeCote()).as("rien n'est mis de côté avant le visa").isZero();
        assertThat(messagesPour(csafc)).extracting(MessageBudget::titre).containsExactly("Visa budgétaire demandé");

        connecteEnUnite(csafc);
        VisaOutput visa = visas.viser(demande.id());

        SituationLigne s = situation(vaccins);
        assertThat(s.misDeCote()).isEqualTo(2_400_000L);
        assertThat(s.disponible()).isEqualTo(7_600_000L);
        assertThat(visa.etat()).isEqualTo(EtatVisa.VISE);
        assertThat(visa.viseParNom()).isEqualTo("Awa Csafc");
        assertThat(visa.viseLe()).isEqualTo(MAINTENANT);
        assertThat(visa.montant()).isEqualTo(2_400_000L);
        assertThat(visa.imputations().getFirst().disponible()).isEqualTo(7_600_000L);
        assertThat(messagesPour(directeur)).extracting(MessageBudget::titre)
                .containsExactly("Visa budgétaire accordé");
    }

    @Test
    @DisplayName("Crédit insuffisant : 409 avec le disponible et le demandé, rien n'est mis de côté")
    void creditInsuffisant() {
        VisaOutput demande = demander(12_400_000L);
        connecteEnUnite(csafc);

        assertThatThrownBy(() -> visas.viser(demande.id())).satisfies(refus("CREDIT_INSUFFISANT"))
                .satisfies(e -> assertThat(compact(e.getMessage()))
                        .contains("disponible10000000FCFA,demandé12400000FCFA,ilmanque2400000FCFA"));
        assertThat(situation(vaccins).misDeCote()).isZero();
        assertThat(visas.consulter(demande.id()).etat()).isEqualTo(EtatVisa.A_VISER);
    }

    @Test
    @DisplayName("Une ligne de recette refuse le visa d'une dépense")
    void mauvaisSens() {
        UUID ventes = jeu.ligne(jeu.suiviSanitaire, jeu.ventesBovins, 5_000_000L);
        connecteEnUnite(directeur);
        VisaOutput demande = visas.demander(new DemanderVisaInput(TypeDepense.ACQUISITION, "DA-1", "Vaccins", null,
                sur(ventes, 100_000L), pdf("da")));
        connecteEnUnite(csafc);

        assertThatThrownBy(() -> visas.viser(demande.id())).satisfies(refus("SENS_DE_LIGNE_INCOMPATIBLE"));
    }

    @Test
    @DisplayName("Quatre yeux : l'auteur d'une demande ne la vise pas")
    void auteurDeLaDemande() {
        connecteEnUnite(csafc);
        VisaOutput demande = visas.demander(new DemanderVisaInput(TypeDepense.MISSION, "TDR-12", "Mission à Garoua",
                null, sur(suivi, 1_200_000L), pdf("tdr")));

        assertThatThrownBy(() -> visas.viser(demande.id())).satisfies(refus("VISA_PAR_SON_AUTEUR"));
        assertThatThrownBy(() -> visas.refuser(new DecisionVisaInput(demande.id(), "Non")))
                .satisfies(refus("VISA_PAR_SON_AUTEUR"));
    }

    @Test
    @DisplayName("Demande abandonnée : le crédit revient ; on ne libère pas deux fois, et un refus veut un motif")
    void liberation() {
        VisaOutput demande = demander(2_400_000L);
        connecteEnUnite(csafc);
        visas.viser(demande.id());

        assertThatThrownBy(() -> visas.abandonner(new DecisionVisaInput(demande.id(), "x")))
                .satisfies(refus("DEMANDE_D_UN_AUTRE"));
        assertThatThrownBy(() -> visas.liberer(new DecisionVisaInput(demande.id(), " ")))
                .satisfies(refus("MOTIF_OBLIGATOIRE"));
        connecteEnUnite(directeur);
        VisaOutput libere = visas.abandonner(new DecisionVisaInput(demande.id(), "Besoin couvert par le stock"));

        assertThat(libere.etat()).isEqualTo(EtatVisa.LIBERE);
        assertThat(libere.motif()).isEqualTo("Besoin couvert par le stock");
        assertThat(situation(vaccins).disponible()).isEqualTo(10_000_000L);
        connecteEnUnite(csafc);
        assertThatThrownBy(() -> visas.liberer(new DecisionVisaInput(demande.id(), "Encore")))
                .satisfies(refus("ETAT_VISA"));
    }

    @Test
    @DisplayName("L'ordonnateur rejette une demande visée de son unité, sans droit de viser : le crédit revient")
    void rejetParLOrdonnateur() {
        connecteEnUnite(csafc);
        VisaOutput demande = visas.demander(new DemanderVisaInput(TypeDepense.ACQUISITION, "DA-2027-0043",
                "Achat de vaccins", null, sur(vaccins, 2_400_000L), pdf("da")));
        connecte(CHEF_BUDGET);
        visas.viser(demande.id());

        doThrow(new AccesRefuseException("VISER_BUDGET")).when(utilsService).hasPermission(Permissions.VISER_BUDGET);
        connecteEnUnite(directeur);
        visas.liberer(new DecisionVisaInput(demande.id(), "Achat reporté"));

        assertThat(situation(vaccins).disponible()).isEqualTo(10_000_000L);
        verify(utilsService).hasAnyPermission(Permissions.VISER_BUDGET, Permissions.SIGNER_BUDGET_ENGAGEMENT_UNITE);
    }

    @Test
    @DisplayName("Refus : la demande est close avec son motif, son auteur est prévenu, une demande retirée avant visa est abandonnée")
    void refusEtRetrait() {
        VisaOutput refusee = demander(100_000L);
        VisaOutput retiree = demander(200_000L);
        assertThat(visas.abandonner(new DecisionVisaInput(retiree.id(), "Doublon")).etat())
                .isEqualTo(EtatVisa.ABANDONNE);
        connecteEnUnite(csafc);

        VisaOutput refus = visas.refuser(new DecisionVisaInput(refusee.id(), "Mauvaise imputation"));

        assertThat(refus.etat()).isEqualTo(EtatVisa.REFUSE);
        assertThat(messagesPour(directeur)).last().satisfies(m ->
                assertThat(m.message()).contains("Mauvaise imputation"));
    }

    @Test
    @DisplayName("Mises de côté de plus de 60 jours : la plus ancienne d'abord, avec son demandeur ; les récentes n'y sont pas")
    void misesDeCoteAnciennes() {
        VisaOutput ancienne = demander(300_000L);
        VisaOutput recente = demander(200_000L);
        connecteEnUnite(csafc);
        visas.viser(ancienne.id());
        visas.viser(recente.id());
        em.flush();
        em.getEntityManager().createNativeQuery("UPDATE budget_visa SET vise_le = vise_le - interval '61 days' "
                + "WHERE id = :id").setParameter("id", ancienne.id()).executeUpdate();
        em.clear();

        connecte(CHEF_BUDGET);
        PageRecord<VisaOutput> anciennes = visas.lister(new ListerVisasInput(null, null, null, null, 60, null,
                Pageable.unpaged()));

        assertThat(anciennes.content()).singleElement().satisfies(v -> {
            assertThat(v.id()).isEqualTo(ancienne.id());
            assertThat(v.demandeurNom()).isEqualTo("Oumarou Directeur");
            assertThat(v.joursDepuisVisa()).isEqualTo(61);
        });
    }

    @Test
    @DisplayName("Périmètre : une autre unité ne voit ni la demande ni sa fiche ; la recherche filtre par texte et état")
    void perimetre() {
        VisaOutput demande = demander(300_000L);
        UUID autreUnite = jeu.ajouterUnite("IT_ABATTOIR", "Abattoir", "/IT_ABATTOIR");
        String etranger = jeu.titulaire(jeu.ajouterPoste("IT_DUO_ABATTOIR", autreUnite), "Jean", "Abattoir");

        ListerVisasInput tout = new ListerVisasInput(jeu.exercice2027, null, null, EtatVisa.A_VISER, null, "vaccins",
                Pageable.unpaged());
        assertThat(visas.lister(tout).content()).extracting(VisaOutput::id).containsExactly(demande.id());
        connecteEnUnite(etranger);
        assertThat(visas.lister(tout).content()).isEmpty();
        assertThatThrownBy(() -> visas.consulter(demande.id())).isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Réparation : usage du véhicule obligatoire, comptable-matières pour un véhicule de service, autorisation du DG après le visa")
    void reparation() {
        connecteEnUnite(directeur);
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.REPARATION_VEHICULE, "FE-7",
                "Embrayage", null, sur(suivi, 650_000L), pdf("fiche")))).satisfies(refus("USAGE_VEHICULE_OBLIGATOIRE"));
        VisaOutput demande = visas.demander(new DemanderVisaInput(TypeDepense.REPARATION_VEHICULE, "FE-7",
                "Embrayage", UsageVehicule.SERVICE, sur(suivi, 650_000L), pdf("fiche")));
        assertThat(demande.initiateur()).isEqualTo("Comptable-matières");

        connecte(DG);
        assertThatThrownBy(() -> visas.autoriser(demande.id())).satisfies(refus("ETAT_VISA"));
        connecteEnUnite(csafc);
        assertThat(visas.viser(demande.id()).autorisationRequise()).isTrue();
        assertThatThrownBy(() -> visas.aEngager(demande.id(), id -> false)).satisfies(refus("AUTORISATION_DG_REQUISE"));
        assertThatThrownBy(() -> visas.autoriser(demande.id())).satisfies(refus("DEUX_ETAPES_MEME_PERSONNE"));
        connecte(DG);
        assertThat(visas.autoriser(demande.id()).autorisationRequise()).isFalse();
        assertThatThrownBy(() -> visas.autoriser(demande.id())).satisfies(refus("DEPENSE_DEJA_AUTORISEE"));
        assertThat(visas.aEngager(demande.id(), id -> false).getEtat()).isEqualTo(EtatVisa.VISE);
    }

    @Test
    @DisplayName("Pièce d'un module : une seule demande par pièce, le module apprend le visa puis la libération")
    void pieceDUnModule() {
        UUID da = UUID.randomUUID();
        connecteEnUnite(directeur);
        PieceAViser piece = new PieceAViser("ACHATS", da, "EB-2027-0009", "Vaccins", vaccins, 400_000L, null);
        UUID visaId = visas.demanderPour(piece);
        assertThat(visas.demanderPour(piece)).isEqualTo(visaId);

        connecteEnUnite(csafc);
        visas.viser(visaId);
        visas.abandonnerPiece("ACHATS", da, "Demande rejetée par le DUO");

        assertThat(evenements.stream(VisaPrononce.class)).extracting(VisaPrononce::pieceId, VisaPrononce::accorde)
                .containsExactly(tuple(da, true), tuple(da, false));
        assertThat(situation(vaccins).misDeCote()).isZero();
        connecteEnUnite(directeur);
        assertThat(visas.demanderPour(piece)).as("une demande libérée peut être refaite").isNotEqualTo(visaId);
    }

    @Test
    @DisplayName("Saisie refusée : type sans visa, pièce absente ou d'un format inconnu, ligne en double")
    void saisieRefusee() {
        connecteEnUnite(directeur);
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.FOIRE, "TDR", "Foire", null,
                sur(vaccins, 1L), pdf("tdr")))).satisfies(refus("TYPE_SANS_VISA"));
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.MISSION, "TDR", "Mission", null,
                sur(vaccins, 1L), null))).satisfies(refus("PIECE_OBLIGATOIRE"));
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.MISSION, "TDR", "Mission", null,
                sur(vaccins, 1L), new MockMultipartFile("document", "tdr.pdf", "application/pdf",
                "<html>".getBytes(StandardCharsets.UTF_8))))).satisfies(refus("PIECE_FORMAT"));
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.MISSION, "TDR", "Mission", null,
                List.of(new ImputationLigne(vaccins, 1L), new ImputationLigne(vaccins, 2L)), pdf("tdr"))))
                .satisfies(refus("LIGNE_EN_DOUBLE"));
        // La somme de deux montants démesurés déborde : sans ce contrôle, la demande passait pour un achat de -2 FCFA.
        assertThatThrownBy(() -> visas.demander(new DemanderVisaInput(TypeDepense.MISSION, "TDR", "Mission", null,
                sur(vaccins, Long.MAX_VALUE), pdf("tdr")))).satisfies(refus("MONTANT_INVALIDE"));
    }
}
