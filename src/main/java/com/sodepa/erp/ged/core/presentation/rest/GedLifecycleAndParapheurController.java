package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedLifecycleService;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.ArchiveWormRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.BatchSignRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.BatchSignResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.DocumentResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.MarkObsoleteRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.ParapheurItemResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.RejectSignatureRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.SignDocumentRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.SignatureIntegrityResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.SubmitValidationRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.ValidationDecisionRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.VersionResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST Lot 3 : cycle de vie strict, circuit de validation workflow, conversion PDF/A-2b,
 * parapheur électronique PAdES et archivage probant WORM.
 */
@RestController
@RequestMapping({"/api/ged/v2", "/api/v1/ged/v2"})
@RequiredArgsConstructor
@Tag(name = "GED v2 — Cycle de vie, Parapheur & WORM", description = "Soumission workflow, signature PAdES + QR Code, conversion PDF/A-2b et archivage probant")
public class GedLifecycleAndParapheurController {

    private final GedLifecycleService lifecycleService;

    @PostMapping("/documents/{id}/soumettre-validation")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Soumettre un document BROUILLON / EN_REVISION en circuit de validation")
    public ResponseEntity<DocumentResponse> submitForValidation(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid SubmitValidationRequest req,
            HttpServletRequest httpRequest) {
        UUID wfOverride = req != null ? req.workflowDefIdOverride() : null;
        String comment = req != null ? req.commentaire() : null;
        var saved = lifecycleService.soumettreEnValidation(id, wfOverride, comment, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @PostMapping("/documents/{id}/validation-decision")
    @PreAuthorize("hasAuthority('WORKFLOW_DECISION')")
    @Operation(summary = "Approuver ou rejeter un document EN_VALIDATION sans circuit multi-étapes externe")
    public ResponseEntity<DocumentResponse> decideValidation(
            @PathVariable UUID id,
            @Valid @RequestBody ValidationDecisionRequest req,
            HttpServletRequest httpRequest) {
        var saved = lifecycleService.deciderValidationDirecte(
                id, req.approved(), req.motif(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @PostMapping("/documents/{id}/convertir-pdfa")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Convertir la version courante du document en PDF/A-2b via Collabora Online")
    public ResponseEntity<VersionResponse> convertToPdfa(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        var converted = lifecycleService.convertirVersionCouranteEnPdfa(id, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(VersionResponse.from(converted));
    }

    @PostMapping("/documents/{id}/signer")
    @PreAuthorize("hasAuthority('SIGN_DOCUMENT_GED')")
    @Operation(summary = "Apposer la signature PAdES + QR Code et archiver la version majeure en WORM")
    public ResponseEntity<VersionResponse> signAndArchiveWorm(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid SignDocumentRequest req,
            HttpServletRequest httpRequest) {
        String raison = req != null ? req.raison() : null;
        String lieu = req != null ? req.lieu() : null;
        boolean archiveNow = req != null && Boolean.TRUE.equals(req.archiverImmediatement());
        var signedVersion = lifecycleService.signerEtArchiverWorm(
                id, raison, lieu, archiveNow, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(VersionResponse.from(signedVersion));
    }

    @PostMapping("/documents/{id}/rejeter-signature")
    @PreAuthorize("hasAuthority('SIGN_DOCUMENT_GED')")
    @Operation(summary = "Rejeter un document au parapheur avec motif et le renvoyer en EN_REVISION")
    public ResponseEntity<DocumentResponse> rejectAtSignature(
            @PathVariable UUID id,
            @Valid @RequestBody RejectSignatureRequest req,
            HttpServletRequest httpRequest) {
        var saved = lifecycleService.rejeterAuParapheur(id, req.motif(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @PostMapping("/documents/{id}/archiver-worm")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Geler un document VALIDE_PUBLIE en ARCHIVE_PROBANT avec verrou WORM")
    public ResponseEntity<DocumentResponse> archiveWorm(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid ArchiveWormRequest req,
            HttpServletRequest httpRequest) {
        String comment = req != null ? req.commentaire() : null;
        var saved = lifecycleService.archiverProbantWorm(id, comment, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @PostMapping("/documents/{id}/obsolete")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Marquer un document validé ou archivé comme OBSOLETE (retire toute publication publique)")
    public ResponseEntity<DocumentResponse> markObsolete(
            @PathVariable UUID id,
            @Valid @RequestBody MarkObsoleteRequest req,
            HttpServletRequest httpRequest) {
        var saved = lifecycleService.marquerObsolete(id, req.motif(), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @GetMapping("/documents/{id}/integrite")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Vérifier l'intégrité SHA-256 et la validité cryptographique PAdES d'une version")
    public ResponseEntity<SignatureIntegrityResponse> verifyIntegrity(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID versionId,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(lifecycleService.verifierIntegriteSignature(id, versionId, httpRequest.getRemoteAddr()));
    }

    @GetMapping("/parapheur")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister la file des documents en attente de signature électronique (A_SIGNER)")
    public ResponseEntity<List<ParapheurItemResponse>> listParapheur(
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(lifecycleService.listerParapheur(limit));
    }

    @PostMapping("/parapheur/signer-lot")
    @PreAuthorize("hasAuthority('SIGN_DOCUMENT_GED')")
    @Operation(summary = "Signer électroniquement par lot (PAdES + WORM) une sélection de documents A_SIGNER")
    public ResponseEntity<BatchSignResponse> signBatch(
            @Valid @RequestBody BatchSignRequest req,
            HttpServletRequest httpRequest) {
        boolean archiveNow = Boolean.TRUE.equals(req.archiverImmediatement());
        return ResponseEntity.ok(lifecycleService.signerParLot(
                req.documentIds(), req.raison(), req.lieu(), archiveNow, httpRequest.getRemoteAddr()));
    }
}
