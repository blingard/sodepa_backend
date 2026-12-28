package com.sodepa.erp.budgetaire.execution.application;

import com.sodepa.erp.budgetaire.exercice.infrastructure.entities.ExerciceBudgetaireEntity;
import com.sodepa.erp.budgetaire.ligne.infrastructure.entities.LigneBudgetaireEntity;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Ce qu'un budget non encore exécutoire laisse engager (RG-BUD-038, H-06).
 *
 * <p>
 * Le moteur d'exécution pose la question ; la réponse vient de l'autorisation
 * donnée par le chef du budget (US-BUD-223).
 * </p>
 */
public interface RegimeTransitoire {

    /**
     * Plafond de chaque ligne à cette date ; vide si aucun régime transitoire
     * n'est autorisé pour l'exercice.
     */
    Optional<Map<UUID, PlafondLigne>> plafonds(ExerciceBudgetaireEntity exercice,
                                               Collection<LigneBudgetaireEntity> lignes, LocalDate date);

    /**
     * @param obligatoire la nature de la ligne fait partie des dépenses autorisées
     * @param montant     total qui peut être mis de côté ou engagé depuis le 1er janvier, en FCFA
     */
    record PlafondLigne(boolean obligatoire, long montant) {
    }
}
