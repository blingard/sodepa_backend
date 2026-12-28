package com.sodepa.erp.budgetaire.plan.infrastructure.entities;

/**
 * État enregistré d'une version du plan de codification.
 *
 * <p>
 * « Programmée », « en vigueur » et « remplacée par une version plus récente »
 * ne sont pas stockés : ils se déduisent des dates d'effet et de l'horloge
 * (voir {@code StatutPlanVersion}). Seul le remplacement d'une version
 * <em>avant</em> sa date d'effet, par un erratum, est un fait à enregistrer.
 * </p>
 */
public enum EtatPlanVersion {

    /** Importée, en attente de la décision d'un second utilisateur. */
    SOUMISE,
    /** Rejetée par le validateur, ou expirée sans décision. */
    REJETEE,
    /** Validée : appliquée à l'arbre, retraits programmés à sa date d'effet. */
    VALIDEE,
    /** Validée puis remplacée, avant sa date d'effet, par une version de même date. */
    REMPLACEE
}
