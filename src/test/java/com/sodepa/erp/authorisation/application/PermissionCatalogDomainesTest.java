package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.share.UtilsService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;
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
        new PermissionCatalogService(mock(UtilsService.class)).listAll(null).forEach(p -> domaines.put(p.code(), p.domaine()));
        assertEquals("TRESORERIE", domaines.get("VIEW_REGIE"));
        assertEquals("ORGANIGRAMME", domaines.get("MANAGE_OBJECTIF_UNITE"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("VALIDATE_SITE_EXPLOITATION"));
        assertEquals("REFERENTIELS", domaines.get("CREATE_REFERENTIEL_TECHNIQUE"));
        assertEquals("REFERENTIELS", domaines.get("VIEW_REFERENTIEL_TECHNIQUE"));
        for (String ged : List.of("VIEW_DOCUMENT_GED", "ARCHIVE_DOCUMENT_GED", "SIGN_DOCUMENT_GED", "DELETE_DOCUMENT_GED")) {
            assertEquals("GED", domaines.get(ged), ged);
        }
        // Comptabilité générale : les listes de choix et les nouvelles permissions.
        assertEquals("TIERS", domaines.get("LIST_ALL_TIERS"));
        assertEquals("JOURNAUX", domaines.get("LIST_ALL_JOURNAUX"));
        assertEquals("ECRITURES", domaines.get("MANAGE_SCHEMA_ECRITURE"));
        assertEquals("ETATS_FINANCIERS", domaines.get("VIEW_ETATS_FINANCIERS"));
        assertEquals("CLOTURE", domaines.get("MANAGE_EXERCICE_COMPTABLE"));
        // Fiscalité et seuils de gestion.
        assertEquals("FISCALITE", domaines.get("VIEW_FISCALITE"));
        assertEquals("FISCALITE", domaines.get("MANAGE_FISCALITE"));
        assertEquals("FISCALITE", domaines.get("MANAGE_SEUIL_GESTION"));
        // Gouvernance des référentiels (MDM).
        assertEquals("MDM", domaines.get("VIEW_REFERENTIEL_MDM"));
        assertEquals("MDM", domaines.get("INIT_FICHE_MDM"));
        assertEquals("MDM", domaines.get("VALIDATE_FICHE_MDM"));
        assertEquals("MDM", domaines.get("MANAGE_REFERENTIEL_MDM"));
        assertEquals("MDM", domaines.get("NUMEROTER_DOCUMENT_MDM"));
        // Notifications.
        assertEquals("NOTIFICATIONS", domaines.get("CONFIGURE_NOTIFICATIONS"));
        assertEquals("NOTIFICATIONS", domaines.get("SUPERVISE_NOTIFICATIONS"));
        assertEquals("NOTIFICATIONS", domaines.get("SEND_NOTIFICATIONS"));
        assertEquals("PAIE", domaines.get("VIEW_PAIE"));
        // Formation : plans, stages, reclassements.
        for (String formation : List.of("VIEW_FORMATION", "MANAGE_FORMATION", "VISER_PLAN_FORMATION_SDRH",
                "VISER_PLAN_FORMATION_DAF", "APPROUVER_PLAN_FORMATION_DG", "ACCORDER_RALLONGE_STAGE_DG",
                "VALIDER_RECLASSEMENT_DG")) {
            assertEquals("FORMATION", domaines.get(formation), formation);
        }
        // Les règles ajoutées ne déplacent pas les permissions existantes.
        assertEquals("CLOTURE", domaines.get("INIT_CREATE_FISCAL_YEAR_CLOSING"));
        assertEquals("JOURNAUX", domaines.get("INIT_CREATE_JOURNAL"));
        assertEquals("TRESORERIE", domaines.get("CREATE_DEPENSE_REGIE"));
        assertEquals("PASTORAL", domaines.get("CREATE_BOVIN"));
        assertEquals("PASTORAL", domaines.get("VIEW_CHEPTEL"));
        assertEquals("RH", domaines.get("VIEW_DEROGATION"));
        assertEquals("ORGANIGRAMME", domaines.get("CREATE_UNITE"));
    }
}
