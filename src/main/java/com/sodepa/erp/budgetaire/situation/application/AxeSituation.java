package com.sodepa.erp.budgetaire.situation.application;

/**
 * Regroupement de la situation d'exécution (US-BUD-110, US-BUD-224).
 *
 * <p>Une ligne portée par une activité sans tâche compte sous cette activité
 * quand on regroupe par tâche : aucun crédit ne sort du total.</p>
 */
public enum AxeSituation {
    /** Arbre programme → action → activité → tâche. */
    PROGRAMME("programme"),
    ACTION("action"),
    ACTIVITE("activité"),
    TACHE("tâche"),
    STRUCTURE("structure"),
    NATURE("nature"),
    SOURCE("source de financement"),
    /** Sans regroupement : une rangée par ligne budgétaire. */
    LIGNE("ligne budgétaire");

    private final String libelle;

    AxeSituation(String libelle) {
        this.libelle = libelle;
    }

    public String libelle() {
        return libelle;
    }
}
