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

    /** Vrai si la référence désigne une ligne d'un exercice non clos ; faux pour une référence vide. */
    boolean existe(String reference);

    /** Nombre maximal de lignes que rend une recherche. */
    int LIMITE = 50;

    /**
     * Lignes des exercices non clos dont les codes (élément, nature, unité)
     * ou les libellés contiennent la recherche, normalisée comme
     * {@link #existe} ; toutes si elle est vide. Au plus {@link #LIMITE}.
     */
    java.util.List<LigneImputable> rechercher(String recherche);

    /**
     * Ligne proposée à la saisie d'une imputation.
     *
     * @param reference forme « élément × nature » que {@link #existe} accepte
     * @param exercice  année de l'exercice
     */
    record LigneImputable(java.util.UUID id, String reference, String libelle, int exercice) {
    }
}
