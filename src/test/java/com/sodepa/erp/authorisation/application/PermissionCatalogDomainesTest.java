package com.sodepa.erp.authorisation.application;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Le catalogue ({@code GET /api/permissions}) range chaque permission dans un
 * domaine, d'après son nom : l'écran d'attribution les groupe ainsi. Une
 * permission propre mal rangée se retrouve dans un domaine étranger, là où
 * l'administrateur ne la cherche pas.
 */
class PermissionCatalogDomainesTest {

    @Test
    @DisplayName("le catalogue range les permissions propres du lot 3 dans leur domaine")
    void domainesDuCatalogue() {
        Map<String, String> domaines = new HashMap<>();
        new PermissionCatalogService().listAll(null).forEach(p -> domaines.put(p.code(), p.domaine()));
        assertEquals("TRESORERIE", domaines.get("VIEW_REGIE"));
        assertEquals("ORGANIGRAMME", domaines.get("MANAGE_OBJECTIF_UNITE"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("VALIDATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_REFERENTIEL_TECHNIQUE"));
        for (String ged : List.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "SIGN_DOCUMENT_GED", "DELETE_DOCUMENT_GED")) {
            assertEquals("GED", domaines.get(ged), ged);
        }
        // Les règles ajoutées ne déplacent pas les permissions existantes.
        assertEquals("TRESORERIE", domaines.get("CREATE_DEPENSE_REGIE"));
        assertEquals("PASTORAL", domaines.get("CREATE_BOVIN"));
        assertEquals("ORGANIGRAMME", domaines.get("CREATE_UNITE"));
    }
}
