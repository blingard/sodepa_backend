package com.sodepa.erp.ged.core.courrier.presentation.rest;

import com.sodepa.erp.ged.core.courrier.application.GecCorrespondantService;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CorrespondantResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateCorrespondantRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.UpdateCorrespondantRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * API REST de l'annuaire des correspondants GEC.
 */
@RestController
@RequestMapping({"/api/ged/courrier/correspondants", "/api/v1/ged/courrier/correspondants"})
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Tag(name = "GEC — Correspondants", description = "Annuaire des expéditeurs et destinataires externes du Service Courrier")
public class GecCorrespondantController {

    private final GecCorrespondantService correspondantService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les correspondants du Service Courrier")
    public ResponseEntity<List<CorrespondantResponse>> list(
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(correspondantService.list(activeOnly));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Créer un nouveau correspondant externe ou institutionnel")
    public ResponseEntity<CorrespondantResponse> create(
            @Valid @RequestBody CreateCorrespondantRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(correspondantService.create(request, httpRequest.getRemoteAddr()));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Mettre à jour un correspondant existant")
    public ResponseEntity<CorrespondantResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCorrespondantRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(correspondantService.update(id, request, httpRequest.getRemoteAddr()));
    }

    @PatchMapping("/{id}/actif")
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Activer ou archiver un correspondant")
    public ResponseEntity<CorrespondantResponse> toggleActif(
            @PathVariable UUID id,
            @RequestParam boolean actif,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(correspondantService.setActif(id, actif, httpRequest.getRemoteAddr()));
    }
}
