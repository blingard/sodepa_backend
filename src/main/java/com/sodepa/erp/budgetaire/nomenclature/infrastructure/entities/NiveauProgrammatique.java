package com.sodepa.erp.budgetaire.nomenclature.infrastructure.entities;

/**
 * Niveau d'un élément de la nomenclature budgétaire, du plus large au plus fin.
 *
 * <p>
 * La SODEPA budgétise en programme → action → activité → tâche (procédure
 * budgétaire, budget-programme). Chaque niveau se rattache au niveau juste
 * au-dessus : la règle est écrite une seule fois, ici, pour les quatre.
 * </p>
 *
 * <p>
 * Les quatre niveaux se saisissent depuis US-BUD-105 : l'activité et la tâche
 * sont là où la procédure chiffre les crédits, avec leurs indicateurs.
 * </p>
 */
public enum NiveauProgrammatique {

    PROGRAMME,
    ACTION,
    ACTIVITE,
    TACHE;

    /**
     * Niveau que doit avoir le parent d'un élément de ce niveau.
     *
     * @return {@code null} pour un programme, qui n'a pas de parent
     */
    public NiveauProgrammatique niveauParent() {
        return ordinal() == 0 ? null : values()[ordinal() - 1];
    }

    /** Libellé lisible, pour les messages d'erreur adressés à l'utilisateur. */
    public String libelle() {
        return switch (this) {
            case PROGRAMME -> "programme";
            case ACTION -> "action";
            case ACTIVITE -> "activité";
            case TACHE -> "tâche";
        };
    }

    /** Libellé précédé de l'article indéfini : « un programme », « une action ». */
    public String avecArticle() {
        return (this == PROGRAMME ? "un " : "une ") + libelle();
    }
}
