package com.sodepa.erp.budgetaire.projet.application.outputs;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.projet.application.EtatProjet;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Projet de budget et ses totaux.
 *
 * @param etatLibelle    suit l'exercice après la validation interne : approuvé par le CA, exécutoire
 * @param manquants      propositions absentes à la consolidation
 * @param recuesDepuis   propositions transmises depuis : la consolidation gagne à être relancée
 * @param depenses       montants en vigueur : arbitrés, ou proposés
 * @param aArbitrer      l'utilisateur peut arbitrer au moins une ligne
 * @param aConsolider    l'utilisateur peut relancer la consolidation
 * @param aPlafonner     l'utilisateur peut fixer les plafonds
 * @param aClore         l'utilisateur peut clore les débats
 * @param aValiderGroupe l'utilisateur peut valider au nom du groupe de travail
 * @param aValider       l'utilisateur peut valider en interne ou refuser
 */
public record ProjetBudgetOutput(int annee, int numero, EtatProjet etat, String etatLibelle, EtatExercice etatExercice,
                                 List<String> manquants, List<String> recuesDepuis, long depensesProposees,
                                 long depenses, long recettesProposees, long recettes, int lignes, int arbitrees,
                                 List<TotalProjet> programmes, List<TotalProjet> structures,
                                 List<TotalProjet> sections, String consolidePar, Instant consolideLe,
                                 String arbitrePar, Instant arbitreLe, String groupePar, Instant groupeLe,
                                 String motifRefus, String validePar, Instant valideLe, boolean aArbitrer,
                                 boolean aConsolider, boolean aPlafonner, boolean aClore, boolean aValiderGroupe,
                                 boolean aValider) {

    /**
     * Total d'un programme, d'une structure ou d'une section.
     *
     * @param id          nul pour une section
     * @param plafond     nul si aucun n'est fixé
     * @param depassement dépenses en vigueur au-delà du plafond ; zéro sinon
     */
    public record TotalProjet(UUID id, String code, String libelle, long depensesProposees, long depenses,
                              long recettesProposees, long recettes, Long plafond, long depassement) {
    }
}
