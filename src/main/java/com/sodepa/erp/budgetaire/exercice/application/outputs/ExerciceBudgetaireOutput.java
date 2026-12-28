package com.sodepa.erp.budgetaire.exercice.application.outputs;

import com.sodepa.erp.budgetaire.commun.NomsActeurs;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.EtatExercice;
import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Exercice budgétaire tel que le lit le client.
 *
 * @param id         identifiant de l'exercice
 * @param annee      année civile
 * @param etat       état dans le cycle préparation → approbation → exécution → clôture
 * @param dateDebut  1er janvier
 * @param dateFin    31 décembre
 * @param creePar    auteur de la demande de création
 * @param creeLe     date de la demande
 * @param validePar  validateur de la demande
 * @param valideLe   date de la validation
 * @param resolutionCa résolution du CA qui a approuvé le budget, {@code null}
 *                     tant que l'exercice est en préparation (US-BUD-102)
 * @param decisionExecutoire décision du DG qui a ouvert les crédits, {@code null}
 *                           tant que le budget n'est pas exécutoire (US-BUD-103)
 * @param closLe     instant de la clôture, {@code null} tant que l'exercice est ouvert (US-BUD-407)
 * @param creditsAnnules crédits de dépense non consommés à la clôture
 * @param creeParNom   prénom et nom de l'auteur, {@code null} s'il est introuvable
 * @param valideParNom prénom et nom du validateur
 */
public record ExerciceBudgetaireOutput(
        UUID id,
        int annee,
        EtatExercice etat,
        LocalDate dateDebut,
        LocalDate dateFin,
        String creePar,
        Instant creeLe,
        String validePar,
        Instant valideLe,
        ResolutionCaOutput resolutionCa,
        DecisionExecutoireOutput decisionExecutoire,
        Instant closLe,
        Long creditsAnnules,
        String creeParNom,
        String valideParNom
) {

    public static ExerciceBudgetaireOutput depuis(ExerciceBudgetaireEntity e, NomsActeurs noms) {
        return new ExerciceBudgetaireOutput(
                e.getId(), e.getAnnee(), e.getEtat(), e.getDateDebut(), e.getDateFin(),
                e.getCreePar(), e.getCreeLe(), e.getValidePar(), e.getValideLe(), ResolutionCaOutput.depuis(e),
                DecisionExecutoireOutput.depuis(e), e.getClosLe(), e.getCreditsAnnules(), noms.de(e.getCreePar()), noms.de(e.getValidePar()));
    }
}
