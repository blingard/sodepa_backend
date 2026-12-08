package com.sodepa.erp.ged.core.domain;

/**
 * États du cycle de vie d'un document logique dans le socle GED / GEC / SAE.
 */
public enum DocumentLifecycleStatus {

    BROUILLON,
    EN_VALIDATION,
    EN_REVISION,
    A_SIGNER,
    VALIDE_PUBLIE,
    ARCHIVE_PROBANT,
    OBSOLETE,
    ELIMINABLE,
    DETRUIT;

    public boolean allowsEditing() {
        return this == BROUILLON || this == EN_REVISION;
    }

    /**
     * Seuls les documents officiellement publiés ou archivés à valeur probante
     * peuvent être exposés à l'extérieur lorsque leur confidentialité est {@link ConfidentialityLevel#PUBLIC_EXTERNE}.
     */
    public boolean allowsExternalExposure() {
        return this == VALIDE_PUBLIE || this == ARCHIVE_PROBANT;
    }

    public boolean isImmutable() {
        return this == ARCHIVE_PROBANT || this == ELIMINABLE || this == DETRUIT;
    }
}
