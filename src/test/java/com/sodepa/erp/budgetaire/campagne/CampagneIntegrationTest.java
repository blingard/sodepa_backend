package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatActe;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.campagne.application.RoleMembre;
import com.sodepa.erp.budgetaire.campagne.application.TypeReunion;
import com.sodepa.erp.budgetaire.campagne.application.inputs.ConvoquerReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.DeposerLivrableInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.EtapeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.ModifierEcheanceInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.MotifCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.OuvrirCampagneInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.PreparerGroupeInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.RedigerLettreInput;
import com.sodepa.erp.budgetaire.campagne.application.inputs.TenirReunionInput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.CampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.EtapeCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.GroupeTravailOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.campagne.application.outputs.ReunionOutput;
import com.sodepa.erp.budgetaire.campagne.infrastructure.adapter.RelanceCampagne;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.organigramme.infrastructure.repo.DerogationPermissionRepository;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Campagne budgétaire (US-BUD-501, US-BUD-502, US-BUD-503)")
class CampagneIntegrationTest extends AvecCampagne {

    @Autowired private RelanceCampagne relance;
    @Autowired private DerogationPermissionRepository derogations;

    @Test
    @DisplayName("Circulaire reçue le 01/07 : 25 étapes en jours ouvrés, la première au 22/07")
    void lancement() {
        connecte(dpd);
        CampagneOutput c = campagnes.ouvrirCampagne(new OuvrirCampagneInput(N, " CIRC-PR-2026-01 ",
                LocalDate.of(2026, 7, 1), "Priorité à la santé animale"));

        assertThat(c.etapes()).hasSize(25);
        assertThat(c.etapes().getFirst().echeance()).isEqualTo(LocalDate.of(2026, 7, 22));
        assertThat(c.etapes()).extracting(EtapeCampagneOutput::echeance).isSorted();
        assertThat(c.lettre()).contains("CIRC-PR-2026-01");
        assertThat(c.aRediger()).isTrue();
        assertThatThrownBy(() -> campagnes.ouvrirCampagne(new OuvrirCampagneInput(N, "X", LocalDate.of(2026, 7, 1), null)))
                .satisfies(refus("CAMPAGNE_OUVERTE"));
    }

    @Test
    @DisplayName("La lettre signée est archivée et notifiée aux chefs de programme et aux chefs d'unité")
    void diffusion() {
        CampagneOutput c = campagneOuverte();

        assertThat(c.etat()).isEqualTo(EtatActe.SIGNE);
        assertThat(c.etapes().subList(0, 3)).allMatch(e -> e.etat() == EtatEtape.FAITE);
        assertThat(messagesPour(chefProgramme)).extracting(MessageBudget::titre).contains("Budget 2027 : lettre-circulaire");
        assertThat(messagesPour(directeur)).extracting(MessageBudget::titre).contains("Budget 2027 : lettre-circulaire");
        assertThat(em.getEntityManager().createQuery("select d.nomFichier from DocumentGedEntity d where d.typeEntite = "
                + "'BUDGET_CAMPAGNE'", String.class).getResultList()).hasSize(1);
        connecte(dpd);
        assertThatThrownBy(() -> campagnes.redigerLettre(new RedigerLettreInput(N, null, "Autre texte")))
                .satisfies(refus("LETTRE_FIGEE"));
    }

    @Test
    @DisplayName("Lettre refusée par le DG : elle revient à la DPD avec son motif ; le DG ne signe pas la sienne")
    void refusDeLaLettre() {
        connecte(dpd);
        campagnes.ouvrirCampagne(new OuvrirCampagneInput(N, "CIRC", LocalDate.of(2026, 7, 1), null));
        campagnes.soumettreLettre(N);
        assertThatThrownBy(() -> campagnes.signerLettre(N)).satisfies(refus("DECISION_PAR_LE_DEMANDEUR"));

        connecte(dg);
        CampagneOutput c = campagnes.refuserLettre(new MotifCampagneInput(N, "Rappeler le plafond des missions"));

        assertThat(c.etat()).isEqualTo(EtatActe.EN_PREPARATION);
        assertThat(c.motifRefus()).isEqualTo("Rappeler le plafond des missions");
        assertThat(c.etapes().getFirst().etat()).isNotEqualTo(EtatEtape.FAITE);
        assertThat(messagesPour(dpd)).extracting(MessageBudget::titre).contains("Lettre-circulaire à revoir");
    }

    @Test
    @DisplayName("Échéance déplacée par le DG : les suivantes se décalent, celles des étapes faites restent")
    void echeances() {
        CampagneOutput avant = campagneOuverte();
        LocalDate nouvelle = LocalDate.of(2026, 12, 15);

        CampagneOutput apres = campagnes.modifierEcheance(new ModifierEcheanceInput(N, 4, nouvelle));

        assertThat(apres.etapes().subList(0, 3)).extracting(EtapeCampagneOutput::echeance)
                .isEqualTo(avant.etapes().subList(0, 3).stream().map(EtapeCampagneOutput::echeance).toList());
        assertThat(apres.etapes().get(3).echeance()).isEqualTo(nouvelle);
        assertThat(apres.etapes().get(4).echeance()).as("deux jours ouvrés plus tard").isEqualTo(LocalDate.of(2026, 12, 17));
        assertThat(apres.etapes()).extracting(EtapeCampagneOutput::echeance).isSorted();
        assertThatThrownBy(() -> campagnes.modifierEcheance(new ModifierEcheanceInput(N, 5, LocalDate.of(2026, 12, 14))))
                .satisfies(refus("ECHEANCE_AVANT_LA_PRECEDENTE"));
        assertThatThrownBy(() -> campagnes.modifierEcheance(new ModifierEcheanceInput(N, 1, nouvelle)))
                .satisfies(refus("ETAPE_FAITE"));
    }

    @Test
    @DisplayName("Révision des CDMT en retard : relance au chef de programme et à la DPD, une fois par semaine")
    void retard() {
        campagneOuverte();
        assertThat(etape(EtapeCampagne.REVISION_CDMT).etat()).isEqualTo(EtatEtape.EN_RETARD);

        assertThat(relance.relancer()).isPositive();
        assertThat(relance.relancer()).as("déjà relancée aujourd'hui").isZero();

        assertThat(messagesPour(chefProgramme)).extracting(MessageBudget::message)
                .anyMatch(m -> m.contains("Révision des CDMT"));
        assertThat(messagesPour(dpd)).extracting(MessageBudget::message).anyMatch(m -> m.contains("Révision des CDMT"));
        assertThat(messagesPour(directeur)).extracting(MessageBudget::message)
                .noneMatch(m -> m.contains("Révision des CDMT")).anyMatch(m -> m.contains("avant-projets des unités"));
        assertThat(etape(EtapeCampagne.REVISION_CDMT).relanceeLe()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    @DisplayName("Livrable déposé : l'étape est faite, sa pièce se lit ; sans document ni observation, refus")
    void livrable() {
        campagneOuverte();
        connecte(dpd);
        int numero = EtapeCampagne.CONSOLIDATION_CDMT.numero();
        assertThatThrownBy(() -> campagnes.deposerLivrable(new DeposerLivrableInput(N, numero, " ", null)))
                .satisfies(refus("LIVRABLE_OBLIGATOIRE"));

        CampagneOutput c = campagnes.deposerLivrable(new DeposerLivrableInput(N, numero, "Consolidé avec la CEA",
                pdf("cdmt")));

        assertThat(c.etapes().get(numero - 1)).satisfies(e -> {
            assertThat(e.etat()).isEqualTo(EtatEtape.FAITE);
            assertThat(e.observation()).isEqualTo("Consolidé avec la CEA");
            assertThat(e.pieces()).extracting(PieceCampagneOutput::nom).containsExactly("cdmt.pdf");
        });
        assertThat(campagnes.rouvrirEtape(new EtapeInput(N, numero)).etapes().get(numero - 1).etat())
                .isNotEqualTo(EtatEtape.FAITE);
    }

    @Test
    @DisplayName("Rapport d'évaluation : une observation ne suffit pas, l'étape n'est faite que sur pièce")
    void evaluationSurPiece() {
        campagneOuverte();
        connecte(dpd);
        int numero = EtapeCampagne.EVALUATION.numero();
        assertThatThrownBy(() -> campagnes.deposerLivrable(new DeposerLivrableInput(N, numero, "Rapport remis", null)))
                .satisfies(refus("PIECE_OBLIGATOIRE"));

        CampagneOutput c = campagnes.deposerLivrable(new DeposerLivrableInput(N, numero, null, pdf("evaluation")));
        assertThat(c.etapes()).filteredOn(e -> e.pieceObligatoire()).singleElement().satisfies(e -> {
            assertThat(e.numero()).isEqualTo(numero);
            assertThat(e.etat()).isEqualTo(EtatEtape.FAITE);
        });
        assertThat(campagnes.deposerLivrable(new DeposerLivrableInput(N, numero, "Transmis au CA", null))
                .etapes().get(numero - 1).observation()).as("la pièce est déjà là").isEqualTo("Transmis au CA");
    }

    @Test
    @DisplayName("Groupe de travail signé : ses membres reçoivent leur droit sur la campagne, borné dans le temps")
    void groupe() {
        campagneOuverte();
        groupeSigne();

        connecte(president);
        GroupeTravailOutput g = groupes.consulterGroupe(N);
        assertThat(g.etat()).isEqualTo(EtatActe.SIGNE);
        assertThat(g.monRole()).isEqualTo(RoleMembre.PRESIDENT);
        assertThat(derogations.findByUtilisateurId(UUID.fromString(president))).singleElement().satisfies(d -> {
            assertThat(d.getPermission()).isEqualTo(Permissions.GET_BUDGET_CAMPAGNE_INFO);
            assertThat(d.getReferenceDecision()).isEqualTo("DEC-2026-041");
            assertThat(d.getDateFin()).isEqualTo(Instant.parse("2027-03-31T23:00:00Z"));
        });
        assertThat(messagesPour(secretaire)).extracting(MessageBudget::titre).contains("Groupe de travail du budget 2027");
    }

    @Test
    @DisplayName("Le groupe a un président et un secrétaire, et personne n'y figure deux fois")
    void composition() {
        campagneOuverte();
        connecte(dpd);
        assertThatThrownBy(() -> groupes.preparerGroupe(new PreparerGroupeInput(N, List.of(
                membre(president, RoleMembre.PRESIDENT))))).satisfies(refus("BUREAU_INCOMPLET"));
        assertThatThrownBy(() -> groupes.preparerGroupe(new PreparerGroupeInput(N, List.of(
                membre(president, RoleMembre.PRESIDENT), membre(president, RoleMembre.SECRETAIRE)))))
                .satisfies(refus("MEMBRE_EN_DOUBLE"));
    }

    @Test
    @DisplayName("Réunion de concertation : convocation, présences, compte rendu et pièce")
    void reunion() {
        campagneOuverte();
        groupeSigne();
        connecte(dpd);
        GroupeTravailOutput convoquee = groupes.convoquerReunion(new ConvoquerReunionInput(N, TypeReunion.CONCERTATION,
                "Validation du chronogramme", Instant.parse("2026-11-27T09:00:00Z"), "Salle du conseil", null));
        UUID id = convoquee.reunions().getFirst().id();
        assertThat(etape(EtapeCampagne.CONVOCATION).etat()).isEqualTo(EtatEtape.FAITE);

        GroupeTravailOutput tenue = groupes.tenirReunion(new TenirReunionInput(N, id, List.of(UUID.fromString(president)),
                "Chronogramme validé.", List.of(pdf("presence"))));

        assertThat(tenue.reunions()).singleElement().satisfies(r -> {
            assertThat(r.compteRendu()).isEqualTo("Chronogramme validé.");
            assertThat(r.pieces()).extracting(PieceCampagneOutput::nom).containsExactly("presence.pdf");
            assertThat(r.presences()).filteredOn(ReunionOutput.PresenceOutput::present)
                    .extracting(ReunionOutput.PresenceOutput::utilisateurId).containsExactly(UUID.fromString(president));
        });
        assertThat(etape(EtapeCampagne.CONCERTATION).etat()).isEqualTo(EtatEtape.FAITE);
        assertThat(messagesPour(president)).extracting(MessageBudget::titre)
                .contains("Convocation : Validation du chronogramme");
    }
}
