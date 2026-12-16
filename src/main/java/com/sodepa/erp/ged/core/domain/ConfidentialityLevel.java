package com.sodepa.erp.ged.core.domain;

/**
 * Les 5 niveaux de confidentialité documentaire du socle GED.
 * <p>
 * L'ordre numérique croissant exprime un niveau de restriction croissant :
 * {@link #PUBLIC_EXTERNE} (0) jusqu'à {@link #TRES_CONFIDENTIEL} (4).
 * </p>
 */
public enum ConfidentialityLevel {

    /** Diffusion publique possible après validation, exclusivement en PDF/A-2b officiel. */
    PUBLIC_EXTERNE(0),
    /** Accessible à tout collaborateur authentifié de l'organisation. */
    PUBLIC_INTERNE(1),
    /** Restreint à l'unité propriétaire, sa hiérarchie ascendante et aux ACL explicites. */
    RESTREINT_UNITE(2),
    /** Restreint aux seules ACL explicites, avec filigrane dynamique obligatoire. */
    CONFIDENTIEL(3),
    /** Restreint aux ACL nominatives strictes, invisible hors habilitation, audit de chaque lecture. */
    TRES_CONFIDENTIEL(4);

    private final int level;

    ConfidentialityLevel(int level) {
        this.level = level;
    }

    public int level() {
        return level;
    }

    public boolean isExternallyPublishable() {
        return this == PUBLIC_EXTERNE;
    }

    public boolean requiresDynamicWatermark() {
        return this == CONFIDENTIEL || this == TRES_CONFIDENTIEL;
    }

    public boolean requiresReadAudit() {
        return this == TRES_CONFIDENTIEL;
    }
}
