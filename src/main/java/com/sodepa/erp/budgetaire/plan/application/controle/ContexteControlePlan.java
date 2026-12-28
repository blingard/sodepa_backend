package com.sodepa.erp.budgetaire.plan.application.controle;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedSet;
import java.util.UUID;

/**
 * Ce que les contrôles d'un plan ont besoin de savoir hors du fichier : les
 * utilisateurs, et l'usage des éléments par les lignes budgétaires.
 *
 * <p>
 * Séparé des contrôles pour qu'ils restent sans base ni Spring, et se testent
 * en unitaire.
 * </p>
 */
public interface ContexteControlePlan {

    /** Année de la date d'effet : les exercices de cette année et des suivantes sont gouvernés par le plan. */
    int anneeEffet();

    /** L'utilisateur actif qui porte cet identifiant de connexion (comparé sans tenir compte de la casse). */
    Optional<ResponsablePlan> responsableActif(String login);

    /**
     * Parmi ces codes d'éléments de l'arbre en vigueur, ceux qu'une ligne d'un
     * exercice d'année ≥ {@link #anneeEffet()} cite, avec ces années.
     */
    Map<String, SortedSet<Integer>> exercicesGouvernesCitant(Collection<String> codes);

    /** Parmi ces codes d'éléments de l'arbre en vigueur, ceux qu'une ligne d'un exercice non clos cite. */
    Set<String> budgetesSurExerciceOuvert(Collection<String> codes);

    /**
     * Responsable désigné dans un plan.
     *
     * @param id    utilisateur
     * @param login identifiant de connexion, tel qu'enregistré
     */
    record ResponsablePlan(UUID id, String login) {
    }
}
