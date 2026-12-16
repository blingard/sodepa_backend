package com.sodepa.erp.authorisation.application;

import com.sodepa.erp.utils.DomainePermission;
import com.sodepa.erp.utils.Permissions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Le catalogue ({@code GET /api/permissions}) rend le domaine et la description
 * que chaque permission déclare (lot 5). Il les devinait auparavant d'après des
 * morceaux du nom : une permission nouvelle pouvait tomber dans un domaine
 * étranger, là où l'administrateur ne la cherche pas.
 */
class PermissionCatalogDomainesTest {

    private final PermissionCatalogService catalogue = new PermissionCatalogService();

    @Test
    @DisplayName("chaque permission a une description rédigée, en phrase terminée par un point")
    void descriptionsRedigees() {
        List<String> ecarts = new ArrayList<>();
        for (Permissions p : Permissions.values()) {
            String description = p.description();
            if (description == null || description.isBlank() || !description.endsWith(".")) {
                ecarts.add(p + " : « " + description + " »");
            }
        }
        assertEquals(List.of(), ecarts);
    }

    @Test
    @DisplayName("aucun domaine n'est vide, et les groupes suivent l'ordre des domaines")
    void groupesDansLOrdreDesDomaines() {
        List<DomainePermission> vides = Arrays.stream(DomainePermission.values())
                .filter(d -> catalogue.listAll(d).isEmpty())
                .toList();
        assertEquals(List.of(), vides, "domaine sans permission : le retirer ou y ranger ses permissions");

        assertEquals(Arrays.asList(DomainePermission.values()),
                catalogue.listGroupedByDomain().stream().map(PermissionCatalogService.PermissionDomainGroup::domaine).toList());
    }

    @Test
    @DisplayName("le filtre par domaine ne rend que les permissions déclarées dans ce domaine")
    void filtreParDomaine() {
        assertEquals(List.of(Permissions.WORKFLOW_CONFIG, Permissions.WORKFLOW_CIRCUIT_LIRE,
                        Permissions.WORKFLOW_CIRCUIT_CREER, Permissions.WORKFLOW_CIRCUIT_MODIFIER,
                        Permissions.WORKFLOW_CIRCUIT_ACTIVER, Permissions.WORKFLOW_CIRCUIT_DUPLIQUER,
                        Permissions.WORKFLOW_CIRCUIT_TESTER, Permissions.WORKFLOW_SUPERVISION,
                        Permissions.WORKFLOW_INSTANCE_SUSPENDRE, Permissions.WORKFLOW_DECISION,
                        Permissions.WORKFLOW_SUBSTITUTION),
                catalogue.listAll(DomainePermission.CIRCUITS).stream().map(PermissionCatalogService.PermissionDescriptor::code).toList());
        assertEquals(DomainePermission.ACHATS, Permissions.ENGAGE_BUDGET.domaine());
        assertEquals(DomainePermission.BUDGET, Permissions.BUDGET_CLOTURE_EXERCICE.domaine());
    }
}
