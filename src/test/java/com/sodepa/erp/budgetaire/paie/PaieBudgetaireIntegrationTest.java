package com.sodepa.erp.budgetaire.paie;

import com.sodepa.erp.budgetaire.depense.infrastructure.entities.ImputationLigne;
import com.sodepa.erp.budgetaire.engagement.AvecEngagements;
import com.sodepa.erp.budgetaire.engagement.infrastructure.entities.EtatEngagement;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.paie.application.inputs.EngagerPaieInput;
import com.sodepa.erp.budgetaire.paie.application.inputs.MoisPaieInput;
import com.sodepa.erp.budgetaire.paie.application.outputs.LignePaieOutput;
import com.sodepa.erp.budgetaire.paie.application.outputs.PaieMoisOutput;
import com.sodepa.erp.budgetaire.paie.application.outputs.ResultatPaieOutput;
import com.sodepa.erp.budgetaire.paie.infrastructure.adapter.PaieBudgetaireAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

/** US-BUD-221 : engager et signer la paie du mois, sur PostgreSQL. */
@DisplayName("US-BUD-221 — engagement de la paie du mois")
class PaieBudgetaireIntegrationTest extends AvecEngagements {

    @Autowired private PaieBudgetaireAdapter paie;

    private UUID salairesRanch;
    private UUID cnpsRanch;
    private UUID salairesAbattoir;
    private String chefBudget;
    private String dg;

    @BeforeEach
    void lignesDePersonnel() {
        UUID salaires = jeu.ajouterNature("6611", "Salaires");
        UUID cnps = jeu.ajouterNature("6641", "Cotisations CNPS");
        UUID abattoir = jeu.ajouterStructure("IT_ABATTOIR", "Abattoir de Yaoundé");
        salairesRanch = jeu.ligne(jeu.suiviSanitaire, salaires, 60_000_000L);
        cnpsRanch = jeu.ligne(jeu.suiviSanitaire, cnps, 12_000_000L);
        salairesAbattoir = jeu.ligne(abattoir, jeu.suiviSanitaire, salaires, 2_000_000L);
        ouvrir(salairesRanch, 60_000_000L);
        ouvrir(cnpsRanch, 12_000_000L);
        ouvrir(salairesAbattoir, 2_000_000L);
        chefBudget = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_BUDGET", jeu.ndokayo), "Chef", "Budget");
        dg = jeu.titulaire(jeu.ajouterPoste("POSTE_DG", jeu.ndokayo), "Directeur", "General");
        connecte(AGENT_SB);
    }

    private ResultatPaieOutput engagerMars() {
        return paie.engager(new EngagerPaieInput(2027, 3, "PAIE-2027-03", List.of(
                new ImputationLigne(salairesRanch, 5_000_000L), new ImputationLigne(cnpsRanch, 1_000_000L),
                new ImputationLigne(salairesAbattoir, 6_500_000L)), pdf("etats")));
    }

    @Test
    @DisplayName("Un bon par structure et par nature, envoyé au DG ; il signe tout d'un geste et la paie devient due")
    void engagerPuisSigner() {
        PaieMoisOutput mars = engagerMars().paie();

        assertThat(mars.libelle()).isEqualTo("mars 2027");
        assertThat(mars.bons()).isEqualTo(3);
        assertThat(mars.total()).isEqualTo(12_500_000L);
        assertThat(mars.aSigner()).isEqualTo(3);
        assertThat(mars.lignes()).extracting(LignePaieOutput::structure, LignePaieOutput::nature).containsExactlyInAnyOrder(
                tuple("Ranch de Ndokayo", "Salaires"), tuple("Ranch de Ndokayo", "Cotisations CNPS"),
                tuple("Abattoir de Yaoundé", "Salaires"));
        assertThat(messagesPour(dg)).as("un message pour le mois, pas un par bon").hasSize(1);
        assertThat(situation(salairesRanch).engage()).isEqualTo(5_000_000L);
        assertThatThrownBy(() -> paie.signer(new MoisPaieInput(2027, 3))).satisfies(refus("PAS_VOTRE_ETAPE"));

        String financier = jeu.titulaire(jeu.ajouterPoste("POSTE_CHEF_FIN", jeu.ndokayo), "Chef", "Financier");
        connecte(DG);
        assertThat(paie.lister(2027)).singleElement().satisfies(m -> assertThat(m.aDecider()).isTrue());
        PaieMoisOutput signee = paie.signer(new MoisPaieInput(2027, 3));

        assertThat(signee.aSigner()).isZero();
        assertThat(signee.lignes()).extracting(LignePaieOutput::etat).containsOnly(EtatEngagement.LIQUIDE);
        assertThat(situation(salairesRanch).liquide()).isEqualTo(5_000_000L);
        assertThat(messagesPour(financier)).singleElement()
                .satisfies(m -> assertThat(compact(m.message())).contains("3bon(s)", "12500000FCFA"));
        assertThatThrownBy(() -> paie.signer(new MoisPaieInput(2027, 3))).satisfies(refus("PAIE_SANS_BON_A_SIGNER"));
    }

    @Test
    @DisplayName("Qui a engagé la paie ne se voit pas proposer de la signer, même DG")
    void signatureParUnAutre() {
        connecte(DG);

        assertThat(engagerMars().paie().aDecider()).isFalse();
        assertThatThrownBy(() -> paie.signer(new MoisPaieInput(2027, 3))).satisfies(refus("SIGNATURE_PAR_SON_AUTEUR"));
    }

    @Test
    @DisplayName("Ligne insuffisante : l'engagement passe, SB et DAF apprennent le dépassement de 4 500 000")
    void ligneInsuffisante() {
        String daf = jeu.titulaire(jeu.ajouterPoste("POSTE_DIRECTEUR_DAF", jeu.ndokayo), "Directrice", "Daf");
        engagerMars();

        assertThat(situation(salairesAbattoir).disponible()).isEqualTo(-4_500_000L);
        assertThat(List.of(chefBudget, daf)).allSatisfy(compte -> assertThat(messagesPour(compte))
                .filteredOn(m -> m.titre().equals("Ligne dépassée par la paie")).singleElement()
                .satisfies(m -> assertThat(compact(m.message())).contains("Salaires—AbattoirdeYaoundé",
                        "dépasséede4500000FCFA", "réallocationàprévoir")));
    }

    @Test
    @DisplayName("Paie engagée deux fois : la seconde est sans effet ; le mois suivant est libre")
    void pasDeDoubleEngagement() {
        assertThat(engagerMars().dejaEngagee()).isFalse();
        assertThat(engagerMars().dejaEngagee()).isTrue();

        assertThat(situation(salairesRanch).engage()).isEqualTo(5_000_000L);
        paie.engager(new EngagerPaieInput(2027, 4, "PAIE-2027-04", sur(salairesRanch, 5_000_000L), pdf("etats")));
        assertThat(paie.lister(2027)).extracting(PaieMoisOutput::periode).containsExactly("2027-04", "2027-03");
        connecteEnUnite(directeur);
        assertThat(paie.lister(2027).getLast().lignes()).as("un directeur ne voit que son unité").hasSize(2);
    }

    @Test
    @DisplayName("Mois impossible, états absents, ligne d'un autre exercice : refus")
    void saisie() {
        assertThatThrownBy(() -> paie.engager(new EngagerPaieInput(2027, 13, "P", sur(salairesRanch, 1L), pdf("e"))))
                .satisfies(refus("MOIS_INVALIDE"));
        assertThatThrownBy(() -> paie.engager(new EngagerPaieInput(2027, 1, "P", sur(salairesRanch, 1L), null)))
                .satisfies(refus("PIECE_OBLIGATOIRE"));
        UUID autre = jeu.ligneDe(jeu.ajouterExercice(2028, EtatExercice.EXECUTOIRE), jeu.structureNdokayo,
                jeu.achatVaccins, jeu.produitsVeterinaires, 1_000L);
        assertThatThrownBy(() -> paie.engager(new EngagerPaieInput(2027, 1, "P", sur(autre, 1L), pdf("e"))))
                .satisfies(refus("LIGNE_INTROUVABLE"));
    }
}
