package com.sodepa.erp.ged.core.courrier.presentation.rest;

import com.sodepa.erp.ged.core.courrier.application.GecBordereauService;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.BordereauResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GenerateBordereauRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.UpdateBordereauRemiseRequest;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * API REST des bordereaux de transmission PDF du Service Courrier (GEC).
 */
@RestController
@RequestMapping({"/api/ged/courrier/bordereaux", "/api/v1/ged/courrier/bordereaux"})
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Tag(name = "GEC — Bordereaux de Transmission", description = "Génération et suivi de remise des bordereaux PDF GEC")
public class GecBordereauController {

    private final GecBordereauService bordereauService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les bordereaux de transmission visibles par l'utilisateur")
    public ResponseEntity<List<BordereauResponse>> list() {
        return ResponseEntity.ok(bordereauService.listBordereaux());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Générer un bordereau de transmission PDF avec QR code et l'archiver dans le coffre GED")
    public ResponseEntity<BordereauResponse> generate(
            @Valid @RequestBody GenerateBordereauRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bordereauService.generateBordereau(request, httpRequest.getRemoteAddr()));
    }

    @PatchMapping("/{id}/remise")
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Mettre à jour le statut de remise physique / décharge d'un bordereau")
    public ResponseEntity<BordereauResponse> updateRemise(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateBordereauRemiseRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(bordereauService.updateRemiseStatut(id, request.statutRemise(), httpRequest.getRemoteAddr()));
    }
}
