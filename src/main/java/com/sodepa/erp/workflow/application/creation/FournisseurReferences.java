package com.sodepa.erp.workflow.application.creation;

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
}
