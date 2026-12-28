package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.campagne.application.EtapeCampagne;
import com.sodepa.erp.budgetaire.campagne.application.EtatEtape;
import com.sodepa.erp.budgetaire.commun.export.FichierExport;
import com.sodepa.erp.budgetaire.commun.export.FormatExport;
import com.sodepa.erp.budgetaire.depense.application.MessageBudget;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.ligne.infrastructure.repo.LigneBudgetaireRepository;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;
import com.sodepa.erp.budgetaire.projet.application.PartieAnnexe;
import com.sodepa.erp.budgetaire.projet.application.TypeAnnexe;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.inputs.AnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ArbitrerInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ComparerVersionsInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.CompleterAnnexeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterComparaisonInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ExporterProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.FixerPlafondInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.MotifProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.RenvoyerPropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.AnnexesOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ComparaisonOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetDetailOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetResumeOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.PropositionBudgetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.VersionBudgetaireOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.AnnexeAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ArbitrageAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ComparaisonAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ValidationProjetAdapter;
import com.sodepa.erp.share.erreurs.AccesRefuseException;
import com.sodepa.erp.share.erreurs.ApiException;
import com.sodepa.erp.share.erreurs.RessourceIntrouvableException;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

@DisplayName("Projet de budget (US-BUD-510 à US-BUD-514)")
class ProjetBudgetIntegrationTest extends AvecPropositions {

    private static final String VACCINS = "IT-P01-A01-01-T01 × IT-6043";

    @Autowired private ArbitrageAdapter arbitrages;
    @Autowired private ValidationProjetAdapter validations;
    @Autowired private ComparaisonAdapter comparaisons;
    @Autowired private AnnexeAdapter annexes;
    @Autowired private LigneBudgetaireRepository lignesBudget;

    private static ProjetInput projet(int numero) {
        return new ProjetInput(N, numero);
    }

    private ProjetBudgetOutput arbitre() {
        projetConsolide();
        connecte(president);
        arbitrages.arbitrer(new ArbitrerInput(N, 1, ligne(1, VACCINS).id(), 10_000_000L, "Moyens disponibles"));
        return arbitrages.cloreDebats(projet(1));
    }

    private ProjetBudgetOutput valide() {
        arbitre();
        validations.validerParLeGroupe(projet(1));
        connecte(dg);
        return validations.validerProjet(projet(1));
    }

    @Test
    @DisplayName("Deux propositions sur la même ligne s'additionnent, leur origine conservée")
    void consolidation() {
        ProjetBudgetOutput p = projetConsolide();

        assertThat(p.etat()).isEqualTo(EtatProjet.CONSOLIDE);
        assertThat(p.depenses()).isEqualTo(15_000_000L);
        assertThat(p.recettes()).isEqualTo(90_000_000L);
        assertThat(p.manquants()).isEmpty();
        assertThat(p.programmes()).singleElement().satisfies(t -> assertThat(t.depenses()).isEqualTo(15_000_000L));
        assertThat(p.structures()).singleElement().satisfies(t -> assertThat(t.id()).isEqualTo(jeu.structureNdokayo));
        assertThat(p.sections()).extracting(ProjetBudgetOutput.TotalProjet::code)
                .containsExactly("FONCTIONNEMENT", "PRODUITS");
        LigneProjetDetailOutput detail = projets.consulterLigneProjet(new LigneProjetInput(N, 1, ligne(1, VACCINS).id()));
        assertThat(detail.ligne().propose()).isEqualTo(12_000_000L);
        assertThat(detail.origines()).extracting(LigneProjetDetailOutput.Origine::type, LigneProjetDetailOutput.Origine::montant)
                .containsExactlyInAnyOrder(tuple(TypeProposition.PPA, 10_000_000L),
                        tuple(TypeProposition.AVANT_PROJET, 2_000_000L));
        assertThat(etape(EtapeCampagne.CONSOLIDATION_BUDGET).etat()).isEqualTo(EtatEtape.FAITE);
    }

    @Test
    @DisplayName("Avant-projet manquant : signalé, puis consolidation relancée ; les arbitrages des lignes inchangées suivent")
    void relance() {
        UUID faro = jeu.ajouterStructure("IT_FARO", "Ranch de Faro");
        ProjetBudgetOutput premiere = projetConsolide();
        assertThat(premiere.manquants()).containsExactly("Ranch de Faro");
        connecte(president);
        arbitrages.arbitrer(new ArbitrerInput(N, 1, ligne(1, VACCINS).id(), 10_000_000L, "Moyens disponibles"));

        PropositionInput deFaro = new PropositionInput(N, TypeProposition.AVANT_PROJET, faro);
        connecte(directeur);
        propositions.enregistrerLigne(depense(deFaro, jeu.suiviSanitaire, 4_000_000L));
        propositions.transmettreProposition(deFaro);
        connecte(chefBudget);
        ProjetBudgetOutput seconde = consolidation.consoliderProjet(N);

        assertThat(seconde.numero()).isEqualTo(2);
        assertThat(seconde.manquants()).isEmpty();
        assertThat(seconde.depensesProposees()).isEqualTo(19_000_000L);
        assertThat(seconde.depenses()).as("arbitrage repris").isEqualTo(17_000_000L);
        assertThat(projets.listerProjets(N)).extracting(ProjetResumeOutput::etat)
                .containsExactly(EtatProjet.CONSOLIDE, EtatProjet.REMPLACE);
        assertThat(projets.consulterLigneProjet(new LigneProjetInput(N, 2, ligne(2, VACCINS).id())).arbitrages())
                .singleElement().satisfies(a -> assertThat(a.commentaire()).isEqualTo("Moyens disponibles"));
        assertThatThrownBy(() -> arbitrages.cloreDebats(projet(1))).isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("Sans proposition transmise, il n'y a rien à consolider")
    void rienAConsolider() {
        connecte(chefBudget);
        assertThatThrownBy(() -> consolidation.consoliderProjet(N)).satisfies(refus("AUCUNE_PROPOSITION"));
    }

    @Test
    @DisplayName("Dépassement du plafond affiché tant qu'il n'est pas résorbé")
    void plafonds() {
        projetConsolide();
        arbitrages.fixerPlafond(new FixerPlafondInput(N, jeu.programme, null, 13_000_000L));

        assertThat(projets.consulterProjet(projet(1)).programmes()).singleElement().satisfies(t -> {
            assertThat(t.plafond()).isEqualTo(13_000_000L);
            assertThat(t.depassement()).isEqualTo(2_000_000L);
        });
        connecte(president);
        arbitrages.arbitrer(new ArbitrerInput(N, 1, ligne(1, VACCINS).id(), 10_000_000L, "Moyens disponibles"));
        assertThat(projets.consulterProjet(projet(1)).programmes().getFirst().depassement()).isZero();

        arbitrages.fixerPlafond(new FixerPlafondInput(N, jeu.programme, null, null));
        assertThat(projets.consulterProjet(projet(1)).programmes().getFirst().plafond()).isNull();
        assertThatThrownBy(() -> arbitrages.fixerPlafond(new FixerPlafondInput(N, null, null, 1L)))
                .satisfies(refus("PLAFOND_SANS_OBJET"));
    }

    @Test
    @DisplayName("Ligne ramenée de 12 à 10 millions : proposé, arbitré et commentaire gardés, puis retenu à la fin des débats")
    void arbitrages() {
        ProjetBudgetOutput p = arbitre();

        assertThat(p.etat()).isEqualTo(EtatProjet.ARBITRE);
        assertThat(p.arbitrees()).isEqualTo(1);
        LigneProjetOutput l = ligne(1, VACCINS);
        assertThat(l.propose()).isEqualTo(12_000_000L);
        assertThat(l.arbitre()).isEqualTo(10_000_000L);
        assertThat(l.retenu()).isEqualTo(10_000_000L);
        assertThat(l.commentaire()).isEqualTo("Moyens disponibles");
        assertThat(etape(EtapeCampagne.DEBATS).etat()).isEqualTo(EtatEtape.FAITE);
    }

    @Test
    @DisplayName("Arbitrent le groupe et le chef du programme de la ligne ; personne d'autre")
    void quiArbitre() {
        projetConsolide();
        ArbitrerInput arbitrage = new ArbitrerInput(N, 1, ligne(1, VACCINS).id(), 11_000_000L, "Effort");
        connecte(directeur);
        assertThatThrownBy(() -> arbitrages.arbitrer(arbitrage)).isInstanceOf(AccesRefuseException.class);
        connecteEnUnite(directeur);
        assertThatThrownBy(() -> projets.consulterProjet(projet(1))).isInstanceOf(AccesRefuseException.class);

        connecteEnUnite(chefProgramme);
        assertThat(arbitrages.arbitrer(arbitrage).arbitrages()).hasSize(1);
        assertThatThrownBy(() -> arbitrages.arbitrer(arbitrage)).satisfies(refus("MONTANT_INCHANGE"));
        assertThatThrownBy(() -> arbitrages.cloreDebats(projet(1))).as("bureau seulement")
                .isInstanceOf(AccesRefuseException.class);
    }

    @Test
    @DisplayName("Groupe puis DG : le projet est validé et ses lignes deviennent celles de l'exercice")
    void circuit() {
        ProjetBudgetOutput p = valide();

        assertThat(p.etat()).isEqualTo(EtatProjet.VALIDE_DG);
        assertThat(lignesBudget.findByExerciceId(jeu.exercice2027)).hasSize(3)
                .allSatisfy(l -> assertThat(l.getProjetId()).isNotNull())
                .filteredOn(l -> l.getElementId().equals(jeu.achatVaccins)).singleElement()
                .satisfies(l -> assertThat(l.getCreditInitial()).isEqualTo(10_000_000L));
        assertThat(etape(EtapeCampagne.VALIDATION_INTERNE).etat()).isEqualTo(EtatEtape.FAITE);
        connecte(chefBudget);
        assertThatThrownBy(() -> consolidation.consoliderProjet(N)).satisfies(refus("PROJET_AUTRE_ETAT"));

        jeu.exerciceA(EtatExercice.EXECUTOIRE);
        assertThat(projets.consulterProjet(projet(1)).etatLibelle()).isEqualTo("Exécutoire");
    }

    @Test
    @DisplayName("Refus du DG : retour à l'état arbitré avec le motif ; une correction est retenue aussitôt")
    void retourEnArbitrage() {
        arbitre();
        validations.validerParLeGroupe(projet(1));
        connecte(dg);
        ProjetBudgetOutput p = validations.refuserProjet(new MotifProjetInput(N, 1, "Réduire le suivi sanitaire"));

        assertThat(p.etat()).isEqualTo(EtatProjet.ARBITRE);
        assertThat(p.motifRefus()).isEqualTo("Réduire le suivi sanitaire");
        assertThat(messagesPour(president)).extracting(MessageBudget::titre).contains("Projet de budget refusé");
        connecte(president);
        arbitrages.arbitrer(new ArbitrerInput(N, 1, ligne(1, "IT-P01-A01-02 × IT-6043").id(), 2_500_000L, "Demande du DG"));
        assertThat(ligne(1, "IT-P01-A01-02 × IT-6043").retenu()).isEqualTo(2_500_000L);
        assertThat(validations.validerParLeGroupe(projet(1)).motifRefus()).isNull();
    }

    @Test
    @DisplayName("Projet validé par le groupe : ses propositions sont closes ; un refus du DG les rouvre")
    void propositionsCloses() {
        avantProjetTransmis(2_000_000L, 3_000_000L, 90_000_000L);
        connecte(chefProgramme);
        propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, 10_000_000L));
        connecte(chefBudget);
        consolidation.consoliderProjet(N);
        connecte(president);
        arbitrages.cloreDebats(projet(1));
        assertThat(propositions.consulterProposition(avantProjet).aRenvoyer()).isTrue();
        validations.validerParLeGroupe(projet(1));

        assertThat(propositions.consulterProposition(avantProjet).aRenvoyer()).isFalse();
        assertThatThrownBy(() -> propositions.renvoyerProposition(new RenvoyerPropositionInput(avantProjet,
                "Joindre le devis"))).satisfies(refus("PROJET_VALIDE"));
        connecte(chefProgramme);
        PropositionBudgetOutput enRetard = propositions.consulterProposition(ppa);
        assertThat(enRetard.aTransmettre()).isFalse();
        assertThat(enRetard.motifBlocage()).contains("validé par le groupe de travail");
        assertThatThrownBy(() -> propositions.enregistrerLigne(depense(ppa, jeu.suiviSanitaire, 1L)))
                .satisfies(refus("SAISIE_FERMEE"));
        assertThatThrownBy(() -> propositions.transmettreProposition(ppa)).satisfies(refus("SAISIE_FERMEE"));

        connecte(dg);
        validations.refuserProjet(new MotifProjetInput(N, 1, "Attendre le PPA"));
        connecte(chefProgramme);
        assertThat(propositions.consulterProposition(ppa).aTransmettre()).isTrue();
    }

    @Test
    @DisplayName("Un budget déjà saisi ou importé n'est pas écrasé par le projet")
    void budgetDejaSaisi() {
        arbitre();
        jeu.ligne(jeu.achatVaccins, jeu.produitsVeterinaires, 1L);

        assertThatThrownBy(() -> validations.validerParLeGroupe(projet(1))).satisfies(refus("BUDGET_DEJA_SAISI"));
    }

    @Test
    @DisplayName("Consolidé contre budget : par ligne et par regroupement, écart en valeur et en pourcentage ; export Excel")
    void comparaison() throws IOException {
        valide();
        connecte(chefBudget);
        assertThat(comparaisons.listerVersions(N)).extracting(VersionBudgetaireOutput::cle)
                .containsExactly("C1", "A1", "BUDGET");

        ComparaisonOutput c = comparaisons.comparerVersions(new ComparerVersionsInput(N, "C1", "BUDGET", true,
                PageRequest.of(0, 20)));

        assertThat(c.depenses().ecart()).isEqualTo(-2_000_000L);
        assertThat(c.depenses().taux()).isEqualByComparingTo("-13.33");
        assertThat(c.recettes().ecart()).isZero();
        assertThat(c.modifiees()).isEqualTo(1);
        assertThat(c.lignes().content()).singleElement().satisfies(l -> {
            assertThat(l.reference()).isEqualTo(VACCINS);
            assertThat(l.avant()).isEqualTo(12_000_000L);
            assertThat(l.apres()).isEqualTo(10_000_000L);
            assertThat(l.taux()).isEqualByComparingTo("-16.67");
        });
        assertThat(c.programmes()).singleElement().satisfies(e -> assertThat(e.ecart()).isEqualTo(-2_000_000L));
        FichierExport excel = comparaisons.exporterComparaison(new ExporterComparaisonInput(N, "C1", "BUDGET",
                FormatExport.XLSX));
        try (Workbook classeur = WorkbookFactory.create(new ByteArrayInputStream(excel.contenu()))) {
            assertThat(classeur.getNumberOfSheets()).isEqualTo(5);
        }
        assertThatThrownBy(() -> comparaisons.comparerVersions(new ComparerVersionsInput(N, "C1", "C9", false,
                PageRequest.of(0, 20)))).isInstanceOf(RessourceIntrouvableException.class);
    }

    @Test
    @DisplayName("Annexes : exploitation tirée des lignes, plan de trésorerie proposé, complété, puis joint")
    void annexes() {
        valide();
        connecte(chefBudget);
        AnnexesOutput a = annexes.consulterAnnexes(projet(1));

        assertThat(a.exploitation()).extracting(AnnexesOutput.PosteAnnexe::partie, AnnexesOutput.PosteAnnexe::montant)
                .containsExactly(tuple(PartieAnnexe.RESSOURCES, 90_000_000L), tuple(PartieAnnexe.EMPLOIS, 13_000_000L));
        assertThat(a.investissement()).isEmpty();
        assertThat(a.plans()).hasSize(2).allMatch(AnnexesOutput.PlanAnnexe::propose);
        AnnexesOutput.PlanAnnexe tresorerie = a.plans().getFirst();
        assertThat(tresorerie.solde()).hasSize(12).last().isEqualTo(77_000_000L);
        assertThatThrownBy(() -> annexes.joindreAnnexe(new AnnexeInput(N, 1, TypeAnnexe.TRESORERIE)))
                .satisfies(refus("PLAN_A_COMPLETER"));

        annexes.completerAnnexe(new CompleterAnnexeInput(N, 1, TypeAnnexe.TRESORERIE, tresorerie.rangees().stream()
                .map(r -> new CompleterAnnexeInput.RangeeSaisie(r.partie(), r.libelle(), r.montants())).toList()));
        AnnexesOutput jointe = annexes.joindreAnnexe(new AnnexeInput(N, 1, TypeAnnexe.TRESORERIE));

        assertThat(jointe.plans().getFirst().jointLe()).isNotNull();
        assertThat(jointe.plans().getFirst().pieces()).hasSize(1);
        assertThatThrownBy(() -> annexes.completerAnnexe(new CompleterAnnexeInput(N, 1, TypeAnnexe.FINANCEMENT,
                List.of(new CompleterAnnexeInput.RangeeSaisie(PartieAnnexe.EMPLOIS, "Étables", List.of(1L, 2L))))))
                .satisfies(refus("RANGEE_INVALIDE"));
        assertThat(annexes.exporterAnnexes(new ExporterProjetInput(N, 1, FormatExport.PDF)).contenu()).isNotEmpty();
        assertThat(projets.exporterProjet(new ExporterProjetInput(N, 1, FormatExport.XLSX)).contenu()).isNotEmpty();
    }

    @Test
    @DisplayName("Avant la validation interne, les plans ne se complètent pas")
    void annexesTropTot() {
        projetConsolide();
        assertThat(annexes.consulterAnnexes(projet(1)).aCompleter()).isFalse();
        assertThatThrownBy(() -> annexes.completerAnnexe(new CompleterAnnexeInput(N, 1, TypeAnnexe.FINANCEMENT,
                List.of(new CompleterAnnexeInput.RangeeSaisie(PartieAnnexe.EMPLOIS, "Étables", List.of(1L))))))
                .satisfies(refus("ANNEXES_FERMEES"));
    }
}
