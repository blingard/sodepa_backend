package com.sodepa.erp.budgetaire.plan.application.controle;

/**
 * Champ qu'un écart change, avec ses valeurs avant et après, en texte lisible.
 *
 * @param champ {@code libelle}, {@code description}, {@code responsable} ou {@code indicateurs}
 * @param avant valeur dans le plan de départ ; {@code null} si vide
 * @param apres valeur dans le nouveau plan ; {@code null} si vide
 */
public record ChampModifie(String champ, String avant, String apres) {
}
