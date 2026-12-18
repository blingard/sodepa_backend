package com.sodepa.erp.workflow.application.creation;

import com.sodepa.erp.share.doublons.Constat;

import java.util.List;
import java.util.Optional;

/**
 * Liste avec recherche des entités d'un type, pour les champs qui les
 * désignent. Chaque module fournit celles de ses types.
 */
public interface FournisseurReferences {

    /** Type servi, tel que le nomme le catalogue (ex. {@code COMPTE}). */
    String type();

    /** Entités dont le code ou le libellé contient la recherche (toutes si vide), au plus {@code max}. */
    List<OptionReference> rechercher(String recherche, int max);

    /** L'entité que désigne cette valeur, si elle existe. */
    Optional<OptionReference> trouver(String valeur, ReferenceCible.Cle cle);

    /**
     * Refus propre à ce type quand la valeur saisie à une étape ne désigne
     * aucune entité ({@link #trouver} vide) : le même que celui de la
     * création directe, placé sous le champ. Vide par défaut : refus
     * générique {@code REFERENCE_INTROUVABLE}.
     *
     * @param champ  clé du champ saisi
     * @param valeur valeur saisie
     */
    default Optional<Constat> refusIntrouvable(String champ, String valeur) {
        return Optional.empty();
    }
}
