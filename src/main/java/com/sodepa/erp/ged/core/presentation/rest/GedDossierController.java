package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedDossierService;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CreateDossierRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.DossierResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.UpdateDossierRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST de gestion du plan de classement hiérarchique GED.
 */
@RestController
@RequestMapping({"/api/ged/dossiers", "/api/v1/ged/dossiers"})
@RequiredArgsConstructor
@Tag(name = "GED — Plan de classement", description = "Arborescence hiérarchique des dossiers et héritage ACL")
public class GedDossierController {

    private final GedDossierService dossierService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister l'arborescence du plan de classement GED")
    public ResponseEntity<List<DossierResponse>> listDossiers() {
        return ResponseEntity.ok(dossierService.listTree().stream().map(DossierResponse::from).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter un dossier du plan de classement")
    public ResponseEntity<DossierResponse> getDossier(@PathVariable UUID id) {
        return ResponseEntity.ok(DossierResponse.from(dossierService.getById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_GED_DOSSIERS')")
    @Operation(summary = "Créer un nouveau dossier dans le plan de classement")
    public ResponseEntity<DossierResponse> createDossier(
            @Valid @RequestBody CreateDossierRequest req,
            HttpServletRequest httpRequest) {
        var created = dossierService.createDossier(
                new GedDossierService.CreateDossierCommand(
                        req.parentId(), req.code(), req.nom(),
                        req.uniteProprietaireCode(), req.confidentialiteDefaut(), req.heriteAcl(),
                        req.motifDoublon()
                ),
                httpRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(DossierResponse.from(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_GED_DOSSIERS')")
    @Operation(summary = "Renommer ou déplacer un dossier (contrôle anti-cycle)")
    public ResponseEntity<DossierResponse> updateDossier(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDossierRequest req,
            HttpServletRequest httpRequest) {
        var updated = dossierService.updateDossier(
                id, req.nom(), req.newParentId(), req.heriteAcl(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DossierResponse.from(updated));
    }
}
