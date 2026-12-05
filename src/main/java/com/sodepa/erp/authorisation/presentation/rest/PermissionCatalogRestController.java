package com.sodepa.erp.authorisation.presentation.rest;

import com.sodepa.erp.authorisation.application.PermissionCatalogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Catalogue en lecture seule des permissions de l'ERP SODEPA (RFC contrôle d'accès § 5.3).
 * <p>
 * Réservé à qui consulte les droits des utilisateurs ({@code GET_FULL_USER_INFO}) :
 * il alimente les écrans d'administration des profils et des postes.
 */
@RestController
@RequestMapping({"/api/permissions", "/api/v1/permissions"})
@RequiredArgsConstructor
@Tag(name = "Catalogue des Permissions", description = "Référentiel des habilitations fines SODEPA (code, domaine, libellé, description)")
public class PermissionCatalogRestController {

    private final PermissionCatalogService catalogService;

    @GetMapping
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Lister toutes les permissions de l'ERP (filtrable par domaine)")
    public ResponseEntity<List<PermissionCatalogService.PermissionDescriptor>> listerPermissions(
            @RequestParam(required = false) String domaine) {
        return ResponseEntity.ok(catalogService.listAll(domaine));
    }

    @GetMapping("/groupes")
    @PreAuthorize("hasAuthority('GET_FULL_USER_INFO')")
    @Operation(summary = "Lister les permissions regroupées par domaine fonctionnel")
    public ResponseEntity<List<PermissionCatalogService.PermissionDomainGroup>> listerPermissionsParDomaine() {
        return ResponseEntity.ok(catalogService.listGroupedByDomain());
    }
}
