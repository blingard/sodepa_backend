package com.sodepa.erp.budgetaire.ligne.application;

/**
 * Port des modules qui imputent une dépense sur le budget (achats, régies) :
 * la référence d'une ligne reste un texte saisi, mais son existence se
 * vérifie toujours côté serveur.
 *
 * <p>Une référence désigne une ligne d'un exercice non clos (en préparation,
 * approuvé par le CA ou exécutoire) par son identifiant, ou par ses codes
 * « élément × nature » (« P01-A01-01-T01 × NAT-2026-0001 »), éventuellement
 * précédés du code de l'unité de la structure. Casse, accents, espaces et
 * ponctuation ne comptent pas : « p01a0101t01 nat20260001 » désigne la même
 * ligne.</p>
 */
public interface LignesImputables {

    /** Code de refus d'une référence qui ne désigne aucune ligne imputable. */
    String INTROUVABLE = "LIGNE_BUDGETAIRE_INTROUVABLE";

    /** Code de refus d'une référence texte qui désigne plusieurs lignes imputables. */
    String AMBIGUE = "LIGNE_BUDGETAIRE_AMBIGUE";

    /** Vrai si la référence désigne une ligne d'un exercice ouvert à la dépense ; faux pour une référence vide. */
    boolean existe(String reference);

    /**
     * Nombre de lignes d'exercices ouverts que la référence désigne : plus
     * d'une quand les mêmes codes « élément × nature » se retrouvent dans
     * plusieurs structures ou plusieurs exercices ouverts ; 0 pour une
     * référence vide.
     */
    long compter(String reference);

    /** La ligne de cet identifiant, si son exercice est ouvert à la dépense : exécutoire, ou en régime transitoire. */
    java.util.Optional<LigneImputable> imputable(java.util.UUID id);

    /**
     * La ligne de cet identifiant, quel que soit l'état de son exercice : pour
     * afficher une imputation déjà faite, même sur un exercice clos depuis.
     */
    java.util.Optional<LigneImputable> ligne(java.util.UUID id);

    /** Nombre maximal de lignes que rend une recherche. */
    int LIMITE = 50;

    /**
     * Lignes du périmètre de l'utilisateur, d'un exercice ouvert à la dépense, dont les codes (élément, nature, unité)
     * ou les libellés contiennent la recherche, normalisée comme
     * {@link #existe} ; toutes si elle est vide. Au plus {@link #LIMITE}.
     */
    java.util.List<LigneImputable> rechercher(String recherche);

    /**
     * Ligne proposée à la saisie d'une imputation.
     *
     * @param reference forme « élément × nature » que {@link #existe} accepte
     * @param exercice   année de l'exercice
     * @param disponible crédit encore disponible, en FCFA ; sous régime transitoire, reste du plafond de la ligne
     * @param transitoire le budget n'est pas exécutoire : la ligne se dépense dans la limite de son plafond
     */
    record LigneImputable(java.util.UUID id, String reference, String libelle, int exercice, long disponible,
                          boolean transitoire) {
    }
}
