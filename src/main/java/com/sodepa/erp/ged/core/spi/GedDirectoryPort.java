package com.sodepa.erp.ged.core.spi;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Port SPI d'accès à l'annuaire organisationnel (unités, hiérarchie, postes).
 */
public interface GedDirectoryPort {

    Optional<GedOrgUnit> findUnitByCode(String unitCode);

    List<GedOrgUnit> findDescendantUnits(String rootUnitCode);

    List<String> findAncestorUnitCodes(String unitCode);

    Optional<GedOrgPoste> findPosteByCode(String posteCode);

    List<GedOrgPoste> findPostesByUnitCode(String unitCode);

    /** Postes ouverts de l'organisation, ceux qui peuvent signer un document. */
    default List<GedOrgPoste> findActivePostes() {
        return List.of();
    }

    record GedOrgUnit(
            UUID id,
            String code,
            String label,
            String materializedPath,
            String parentUnitCode,
            boolean active
    ) {
    }

    record GedOrgPoste(
            UUID id,
            String code,
            String label,
            String unitCode,
            String superiorPosteCode,
            boolean active
    ) {
    }
}
