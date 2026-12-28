package com.sodepa.erp.budgetaire.campagne;

import com.sodepa.erp.budgetaire.projet.application.TypeProposition;
import com.sodepa.erp.budgetaire.projet.application.VoletBudget;
import com.sodepa.erp.budgetaire.projet.application.inputs.LigneProposeeInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.ListerLignesProjetInput;
import com.sodepa.erp.budgetaire.projet.application.inputs.PropositionInput;
import com.sodepa.erp.budgetaire.projet.application.outputs.LigneProjetOutput;
import com.sodepa.erp.budgetaire.projet.application.outputs.ProjetBudgetOutput;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.ConsolidationAdapter;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.LectureProjet;
import com.sodepa.erp.budgetaire.projet.infrastructure.adapter.PropositionAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;

import java.util.UUID;

/** Campagne ouverte, groupe signé, programmation validée : programmes et unités peuvent proposer. */
abstract class AvecPropositions extends AvecCampagne {

    @Autowired protected PropositionAdapter propositions;
    @Autowired protected ConsolidationAdapter consolidation;
    @Autowired protected LectureProjet projets;

    protected PropositionInput ppa;
    protected PropositionInput avantProjet;

    @BeforeEach
    void ouvrirLaSaisie() {
        campagneOuverte();
        groupeSigne();
        programmationValidee(9_000_000L);
        ppa = new PropositionInput(N, TypeProposition.PPA, jeu.programme);
        avantProjet = new PropositionInput(N, TypeProposition.AVANT_PROJET, jeu.structureNdokayo);
    }

    protected LigneProposeeInput depense(PropositionInput proposition, UUID element, long montant) {
        return new LigneProposeeInput(proposition, null, VoletBudget.FONCTIONNEMENT, jeu.structureNdokayo, element,
                jeu.produitsVeterinaires, jeu.ressourcesPropres, montant, "Campagne " + N);
    }

    protected LigneProposeeInput vente(long montant) {
        return new LigneProposeeInput(avantProjet, null, VoletBudget.PRODUITS, null, jeu.suiviSanitaire,
                jeu.ventesBovins, null, montant, null);
    }

    protected void ppaTransmis(long montant) {
        connecte(chefProgramme);
        propositions.enregistrerLigne(depense(ppa, jeu.achatVaccins, montant));
        propositions.transmettreProposition(ppa);
    }

    /** Vaccins et suivi sanitaire en dépenses, ventes de bovins en recettes. */
    protected void avantProjetTransmis(long vaccins, long suivi, long ventes) {
        connecteEnUnite(directeur);
        propositions.enregistrerLigne(depense(avantProjet, jeu.achatVaccins, vaccins));
        propositions.enregistrerLigne(depense(avantProjet, jeu.suiviSanitaire, suivi));
        propositions.enregistrerLigne(vente(ventes));
        propositions.transmettreProposition(avantProjet);
    }

    /** Vaccins 10 000 000 + 2 000 000, suivi 3 000 000, ventes 90 000 000. */
    protected ProjetBudgetOutput projetConsolide() {
        ppaTransmis(10_000_000L);
        avantProjetTransmis(2_000_000L, 3_000_000L, 90_000_000L);
        connecte(chefBudget);
        return consolidation.consoliderProjet(N);
    }

    protected LigneProjetOutput ligne(int numero, String reference) {
        return projets.listerLignesProjet(new ListerLignesProjetInput(N, numero, null, null, null, false, reference,
                PageRequest.of(0, 20))).content().getFirst();
    }
}
