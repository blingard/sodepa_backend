package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.campagne.application.outputs.PieceCampagneOutput;
import com.sodepa.erp.budgetaire.programmation.application.outputs.DossierOutput;
import com.sodepa.erp.budgetaire.projet.application.TypeProposition;

import java.util.List;
import java.util.UUID;

/**
 * Proposition et ses lignes.
 *
 * @param activites        budgétisé et CDMT de chaque activité ; PPA seulement
 * @param motifBlocage     pourquoi la saisie n'est pas ouverte ; nul si elle l'est ou si l'utilisateur ne fait que lire
 * @param aPreparer        l'utilisateur peut saisir
 * @param aTransmettre     l'utilisateur peut la transmettre
 * @param aRenvoyer        l'utilisateur peut la rendre à son auteur
 * @param aDeclarerSansObjet l'utilisateur peut déclarer que le programme n'a rien à budgétiser
 * @param sansObjetMotif   motif de cette déclaration ; nul si la proposition est chiffrée
 */
public record PropositionBudgetOutput(int annee, TypeProposition type, UUID objetId, String libelle, DossierOutput dossier,
                                List<LigneProposeeOutput> lignes, long depenses, long recettes,
                                List<ActiviteBudgetisee> activites, List<PieceCampagneOutput> pieces,
                                String motifBlocage, boolean aPreparer, boolean aTransmettre, boolean aRenvoyer,
                                boolean aDeclarerSansObjet, String sansObjetMotif) {

    /** @param depassement ce que le budgétisé a de plus que le CDMT ; zéro sinon */
    public record ActiviteBudgetisee(UUID activiteId, String code, String libelle, long cdmt, long budgetise,
                                     long depassement) {
    }
}
