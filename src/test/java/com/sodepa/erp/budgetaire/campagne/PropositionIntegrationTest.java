package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.programmation.application.EtatDossier;
import com.sodepa.erp.budgetaire.programmation.application.inputs.DossierProgrammeInput;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.application.inputs.DeclarerSansObjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.JoindreMaturationInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProposeeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.RenvoyerPropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionResumeOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.RepriseExecutionOutput;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("PPA budgétisé et avant-projets (US-BUD-507, US-BUD-508, US-BUD-509)")
class PropositionIntegrationTest extends AvecPropositions {

    @Test
    @DisplayName("Tâche chiffrée à 10 000 000 : ligne du PPA ; au-delà du CDMT, l'écart est signalé à l'auteur et à la DPD")
    void tacheBudgetisee() {
        connecte(chefProgramme);

        PropositionBudgetOutput p = propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, 10_000_000L));

        assertThat(p.lignes()).singleElement().satisfies(l -> {
            assertThat(l.volet()).isEqualTo(VoletBudget.ACTIVITES);
            assertThat(l.montant()).isEqualTo(10_000_000L);
            assertThat(l.structureId()).isEqualTo(jeu.structureNdokayo);
        });
        assertThat(p.activites()).filteredOn(a -> a.activiteId().equals(jeu.campagneVaccination)).singleElement()
                .satisfies(a -> {
                    assertThat(a.cdmt()).isEqualTo(9_000_000L);
                    assertThat(a.budgetise()).isEqualTo(10_000_000L);
                    assertThat(a.depassement()).isEqualTo(1_000_000L);
                });
        propositions.transmettreProposition(ppa);
        assertThat(messagesPour(dpd)).filteredOn(m -> m.titre().equals("PPA au-delà du CDMT")).singleElement()
                .satisfies(m -> assertThat(compact(m.message())).contains("IT-P01-A01-01de1000000FCFA"));
        assertThat(etape(EtapeCampagne.BUDGETISATION_TACHES).etat()).isEqualTo(EtatEtape.FAITE);
    }

    @Test
    @DisplayName("Un PPA se chiffre par tâche, en dépenses, par le chef du programme")
    void reglesDuPpa() {
        connecte(chefProgramme);
        assertThatThrownBy(() -> propositions.enregistrerLigne(depense(ppa, jeu.suiviSanitaire, 1L)))
                .as("activité non déclinée").satisfies(refus("ELEMENT_PAS_TACHE"));
        assertThatThrownBy(() -> propositions.enregistrerLigne(new LigneProposeeInput(ppa, null, VoletBudget.ACTIVITES,
                jeu.structureNdokayo, jeu.achatVaccins, jeu.ventesBovins, null, 1L, null)))
                .satisfies(refus("NATURE_DE_RECETTE"));
        connecte(directeur);
        assertThatThrownBy(() -> propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, 1L)))
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Sans projet de performance validé, le PPA ne se saisit pas")
    void performanceDAbord() {
        connecte(president);
        performances.consulterPerformance(new DossierProgrammeInput(N, jeu.programme));
        em.getEntityManager().createQuery("delete from PerformanceEntity").executeUpdate();
        connecte(chefProgramme);

        assertThat(propositions.consulterProposition(ppa).motifBlocage()).contains("projet de performance");
        assertThatThrownBy(() -> propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, 1L)))
                .satisfies(refus("SAISIE_FERMEE"));
    }

    @Test
    @DisplayName("Programme sans tâche : son chef déclare le PPA sans objet, l'étape n'attend plus ; un renvoi rouvre la saisie")
    void sansObjet() {
        connecte(president);
        performances.consulterPerformance(new DossierProgrammeInput(N, jeu.programme));
        em.getEntityManager().createQuery("delete from PerformanceEntity").executeUpdate();
        assertThatThrownBy(() -> propositions.declarerSansObjet(new DeclarerSansObjetInput(ppa, "Rien")))
                .as("réservé au chef").isInstanceOf(AccesRefuseException.class);

        connecte(chefProgramme);
        assertThat(propositions.consulterProposition(ppa).aDeclarerSansObjet()).isTrue();
        assertThatThrownBy(() -> propositions.declarerSansObjet(new DeclarerSansObjetInput(ppa, " ")))
                .satisfies(refus("MOTIF_OBLIGATOIRE"));
        PropositionBudgetOutput p = propositions.declarerSansObjet(new DeclarerSansObjetInput(ppa, "Programme suspendu"));
        assertThat(p.dossier().etat()).isEqualTo(EtatDossier.SOUMIS);
        assertThat(p.sansObjetMotif()).isEqualTo("Programme suspendu");
        assertThat(p.aDeclarerSansObjet()).isFalse();
        assertThat(etape(EtapeCampagne.BUDGETISATION_TACHES).etat()).isEqualTo(EtatEtape.FAITE);
        assertThat(messagesPour(president)).extracting(MessageBudget::titre).contains("PPA déclaré sans objet");

        connecte(secretaire);
        assertThat(propositions.renvoyerProposition(new RenvoyerPropositionInput(ppa, "À chiffrer")).sansObjetMotif())
                .isNull();
        assertThat(etape(EtapeCampagne.BUDGETISATION_TACHES).etat()).isNotEqualTo(EtatEtape.FAITE);
    }

    @Test
    @DisplayName("Un PPA chiffré ne se déclare pas sans objet, un avant-projet jamais")
    void sansObjetRefuse() {
        connecte(chefProgramme);
        propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, 1_000L));
        assertThat(propositions.consulterProposition(ppa).aDeclarerSansObjet()).isFalse();
        assertThatThrownBy(() -> propositions.declarerSansObjet(new DeclarerSansObjetInput(ppa, "Rien")))
                .satisfies(refus("PROPOSITION_CHIFFREE"));
        assertThatThrownBy(() -> propositions.declarerSansObjet(new DeclarerSansObjetInput(avantProjet, "Rien")))
                .satisfies(refus("SANS_OBJET_RESERVE_AU_PPA"));
    }

    @Test
    @DisplayName("Avant-projet : chaque montant va dans son volet ; transmis, il est figé et le groupe prévenu")
    void avantProjet() {
        connecteEnUnite(directeur);
        assertThatThrownBy(() -> propositions.enregistrerLigne(new LigneProposeeInput(avantProjet, null,
                VoletBudget.INVESTISSEMENTS, null, jeu.suiviSanitaire, jeu.produitsVeterinaires, jeu.ressourcesPropres,
                1L, null))).satisfies(refus("VOLET_INCOHERENT"));
        assertThatThrownBy(() -> propositions.transmettreProposition(avantProjet)).satisfies(refus("PROPOSITION_VIDE"));

        propositions.enregistrerLigne(depense(avantProjet, jeu.suiviSanitaire, 3_000_000L));
        assertThatThrownBy(() -> propositions.enregistrerLigne(depense(avantProjet, jeu.suiviSanitaire, 1L)))
                .satisfies(refus("LIGNE_EXISTANTE"));
    }

    @Test
    @DisplayName("Avant-projet transmis : non modifiable par l'unité, groupe notifié, pièces jointes conservées")
    void transmission() {
        connecteEnUnite(directeur);
        propositions.enregistrerLigne(depense(avantProjet, jeu.suiviSanitaire, 3_000_000L));
        propositions.joindreMaturation(new JoindreMaturationInput(avantProjet, pdf("tdr")));
        PropositionBudgetOutput p = propositions.transmettreProposition(avantProjet);

        assertThat(p.dossier().etat()).isEqualTo(EtatDossier.SOUMIS);
        assertThat(p.aPreparer()).isFalse();
        assertThat(p.pieces()).extracting(PieceCampagneOutput::nom).containsExactly("tdr.pdf");
        assertThatThrownBy(() -> propositions.enregistrerLigne(vente(1L))).satisfies(refus("DOSSIER_FIGE"));
        assertThat(messagesPour(president)).extracting(MessageBudget::titre).contains("Avant-projet de budget transmis");
        assertThat(etape(EtapeCampagne.AVANT_PROJETS).etat()).isEqualTo(EtatEtape.FAITE);

        connecte(secretaire);
        PropositionBudgetOutput rendu = propositions.renvoyerProposition(new RenvoyerPropositionInput(avantProjet,
                "Joindre le devis"));
        assertThat(rendu.dossier().motifRenvoi()).isEqualTo("Joindre le devis");
        assertThat(etape(EtapeCampagne.AVANT_PROJETS).etat()).isNotEqualTo(EtatEtape.FAITE);
        connecteEnUnite(directeur);
        assertThat(propositions.consulterProposition(avantProjet).aPreparer()).isTrue();
    }

    @Test
    @DisplayName("Une unité ne lit que son avant-projet")
    void perimetre() {
        UUID faro = jeu.ajouterStructure("IT_FARO", "Ranch de Faro");
        connecteEnUnite(directeur);

        assertThat(propositions.listerPropositions(N)).extracting(PropositionResumeOutput::objetId)
                .containsExactly(jeu.structureNdokayo);
        assertThatThrownBy(() -> propositions.consulterProposition(new PropositionInput(N, TypeProposition.AVANT_PROJET,
                faro))).isInstanceOf(AccesRefuseException.class);
        connecte(chefBudget);
        assertThat(propositions.listerPropositions(N)).extracting(PropositionResumeOutput::objetId)
                .contains(jeu.programme, jeu.structureNdokayo, faro);
    }

    @Test
    @DisplayName("Partir de 2026 : crédit ouvert, engagé et liquidé en regard ; ventes des douze derniers mois")
    void reprise() {
        UUID ventes2026 = ligneExecutee(exercice2026, jeu.suiviSanitaire, jeu.ventesBovins, 80_000_000L, JANVIER);
        recette(ventes2026, 50_000_000L, LocalDate.of(2026, 5, 10));
        UUID exercice2025 = jeu.ajouterExercice(2025, EtatExercice.EXECUTOIRE);
        UUID ventes2025 = ligneExecutee(exercice2025, jeu.suiviSanitaire, jeu.ventesBovins, 70_000_000L,
                LocalDate.of(2025, 1, 1));
        recette(ventes2025, 7_000_000L, LocalDate.of(2025, 12, 1));
        recette(ventes2025, 40_000_000L, LocalDate.of(2025, 11, 30));
        connecteEnUnite(directeur);

        RepriseExecutionOutput r = propositions.reprendreExecution(avantProjet);

        assertThat(r.reprises()).isEqualTo(2);
        assertThat(r.ignorees()).isEmpty();
        assertThat(r.proposition().lignes()).filteredOn(l -> l.natureId().equals(jeu.produitsVeterinaires))
                .singleElement().satisfies(l -> {
                    assertThat(l.montant()).isEqualTo(12_000_000L);
                    assertThat(l.creditPrecedent()).isEqualTo(12_000_000L);
                    assertThat(l.engagePrecedent()).isEqualTo(5_000_000L);
                    assertThat(l.realisePrecedent()).isEqualTo(3_000_000L);
                });
        assertThat(r.proposition().lignes()).filteredOn(l -> l.volet() == VoletBudget.PRODUITS).singleElement()
                .satisfies(l -> assertThat(l.montant()).as("du 01/12/2025 au 30/11/2026").isEqualTo(57_000_000L));
        assertThat(propositions.reprendreExecution(avantProjet).reprises()).as("lignes déjà saisies").isZero();
    }

    @Test
    @DisplayName("Un PPA reprend ses tâches ; une activité sans tâche est signalée, et non passée sous silence")
    void repriseDuPpa() {
        ligneExecutee(exercice2026, jeu.suiviSanitaire, jeu.produitsVeterinaires, 4_000_000L, JANVIER);
        connecte(chefProgramme);

        RepriseExecutionOutput r = propositions.reprendreExecution(ppa);

        assertThat(r.proposition().lignes()).allSatisfy(l -> assertThat(l.elementId()).isEqualTo(jeu.achatVaccins));
        assertThat(r.ignorees()).containsExactly("IT-P01-A01-02 : activité à décliner d'abord en tâches");
    }
}
