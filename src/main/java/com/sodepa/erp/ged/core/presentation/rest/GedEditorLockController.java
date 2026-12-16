package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedCollaboraSessionService;
import com.sodepa.erp.ged.core.application.GedLockService;
import com.sodepa.erp.ged.core.application.GedTemplateMergeService;
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CheckInRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CollaboraSessionRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CollaboraSessionResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CreateFromTemplateRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.DocumentResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.ForceUnlockRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.HeartbeatLockRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.LockStatusResponse;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Contrôleur REST Lot 2 GED : sessions Collabora Online, verrous exclusifs Check-Out / Check-In
 * et création de documents par fusion de modèles Apache POI.
 */
@RestController
@RequestMapping({"/api/ged/v2/documents", "/api/v1/ged/v2/documents"})
@RequiredArgsConstructor
@Tag(name = "GED v2 — Collabora, Verrous & Modèles", description = "Édition collaborative Collabora Online, Check-Out/Check-In et fusion POI")
public class GedEditorLockController {

    private final GedCollaboraSessionService sessionService;
    private final GedLockService lockService;
    private final GedTemplateMergeService templateMergeService;
    private final GedIdentityPort identityPort;
    private final com.sodepa.erp.ged.core.spi.GedDirectoryPort directoryPort;

    @PostMapping("/{id}/edit-session")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Ouvrir une session Collabora Online (EDIT avec Check-Out ou repli VIEW)")
    public ResponseEntity<CollaboraSessionResponse> openEditSession(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid CollaboraSessionRequest req,
            HttpServletRequest httpRequest) {
        String mode = req != null ? req.mode() : "EDIT";
        return ResponseEntity.ok(sessionService.openSession(id, mode, httpRequest.getRemoteAddr()));
    }

    @GetMapping("/{id}/verrou")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter l'état du verrou exclusif Check-Out / Check-In d'un document")
    public ResponseEntity<LockStatusResponse> getLockStatus(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        String currentUserId = identityPort.requireCurrentActor().userId();
        return ResponseEntity.ok(
                lockService.getActiveLockForActor(id, httpRequest.getRemoteAddr())
                        .map(lock -> LockStatusResponse.from(lock, currentUserId))
                        .orElseGet(() -> LockStatusResponse.unlocked(id))
        );
    }

    @PostMapping("/{id}/verrou/check-out")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Acquérir manuellement le verrou exclusif Check-Out sur un document éditable")
    public ResponseEntity<LockStatusResponse> checkOut(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        String currentUserId = identityPort.requireCurrentActor().userId();
        GedVerrouEntity lock = lockService.checkOut(id, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(LockStatusResponse.from(lock, currentUserId));
    }

    @PostMapping("/{id}/verrou/heartbeat")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Prolonger le TTL du verrou exclusif détenu par l'utilisateur courant")
    public ResponseEntity<LockStatusResponse> heartbeat(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid HeartbeatLockRequest req,
            HttpServletRequest httpRequest) {
        String currentUserId = identityPort.requireCurrentActor().userId();
        String token = req != null ? req.lockToken() : null;
        GedVerrouEntity lock = lockService.heartbeat(id, token, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(LockStatusResponse.from(lock, currentUserId));
    }

    @PostMapping("/{id}/verrou/check-in")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Libérer le verrou exclusif Check-In détenu par l'utilisateur courant")
    public ResponseEntity<Void> checkIn(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid CheckInRequest req,
            HttpServletRequest httpRequest) {
        String token = req != null ? req.lockToken() : null;
        String comment = req != null ? req.commentaire() : null;
        lockService.checkIn(id, token, comment, httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/verrou/forcer-liberation")
    @PreAuthorize("hasAuthority('FORCE_UNLOCK_GED')")
    @Operation(summary = "Forcer la libération d'un verrou exclusif (action auditée avec motif obligatoire)")
    public ResponseEntity<Void> forceUnlock(
            @PathVariable UUID id,
            @Valid @RequestBody ForceUnlockRequest req,
            HttpServletRequest httpRequest) {
        lockService.forceUnlock(id, req.motif(), httpRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/postes-emetteurs")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Postes que l'utilisateur occupe aujourd'hui, au nom desquels il peut émettre un document")
    public java.util.List<com.sodepa.erp.ged.core.presentation.dto.GedDtos.PosteEmetteurResponse> postesEmetteurs() {
        return identityPort.postesEmetteurs().stream()
                .map(p -> new com.sodepa.erp.ged.core.presentation.dto.GedDtos.PosteEmetteurResponse(
                        p.posteCode(), p.posteIntitule(), p.uniteCode(), p.uniteIntitule()))
                .toList();
    }

    @GetMapping("/postes-signataires")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Postes ouverts de l'organisation, qui peuvent signer un document")
    public java.util.List<com.sodepa.erp.ged.core.presentation.dto.GedDtos.PosteEmetteurResponse> postesSignataires() {
        java.util.Map<String, String> unites = new java.util.HashMap<>();
        return directoryPort.findActivePostes().stream()
                .map(p -> new com.sodepa.erp.ged.core.presentation.dto.GedDtos.PosteEmetteurResponse(
                        p.code(), p.label(), p.unitCode(),
                        p.unitCode() == null ? null : unites.computeIfAbsent(p.unitCode(), code ->
                                directoryPort.findUnitByCode(code)
                                        .map(com.sodepa.erp.ged.core.spi.GedDirectoryPort.GedOrgUnit::label)
                                        .orElse(code))))
                .toList();
    }

    @PostMapping("/depuis-modele")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Créer un nouveau document GED en fusionnant le modèle bureautique (.docx/.xlsx) du type")
    public ResponseEntity<DocumentResponse> createFromTemplate(
            @Valid @RequestBody CreateFromTemplateRequest req,
            HttpServletRequest httpRequest) {
        var res = templateMergeService.createDocumentFromTemplate(
                new GedTemplateMergeService.CreateFromTemplateCommand(
                        req.typeDocumentId(),
                        req.typeDocumentCode(),
                        req.dossierId(),
                        req.titre(),
                        req.description(),
                        req.posteEmetteurCode(),
                        req.posteSignataireCode(),
                        req.niveauConfidentialite(),
                        req.metadonnees(),
                        req.typeCibleLien(),
                        req.cibleIdLien(),
                        req.roleLien()
                ),
                httpRequest.getRemoteAddr()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DocumentResponse.from(res.document(), res.duplicateDocumentIds()));
    }
}
