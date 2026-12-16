package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedRetentionService;
import com.sodepa.erp.ged.core.application.GedRetentionService.EliminationBordereauDetail;
import com.sodepa.erp.ged.core.application.GedRetentionService.EliminationBordereauSummary;
import com.sodepa.erp.ged.core.application.GedRetentionService.SaeEligibleDocumentItem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * API REST du Système d'Archivage Électronique (SAE NF Z42-013) :
 * calcul DUA, gel juridique {@code Legal Hold}, bordereaux d'élimination Maker-Checker
 * et certificat PDF d'élimination.
 */
@RestController
@RequestMapping({"/api/ged/sae", "/api/v1/ged/sae"})
@RequiredArgsConstructor
@Tag(name = "GED — SAE Conservation & Élimination", description = "Gestion DUA, Legal Hold et élimination Maker-Checker NF Z42-013")
public class GedSaeRetentionController {

    private final GedRetentionService retentionService;

    public record LegalHoldRequest(
            @NotNull Boolean enabled,
            @NotBlank @Size(min = 5, max = 500) String motif
    ) {
    }

    public record ProposeEliminationRequest(
            @NotEmpty List<UUID> documentIds,
            @NotBlank @Size(min = 5, max = 500) String motif
    ) {
    }

    public record DecideEliminationRequest(
            @NotNull Boolean approuver,
            @Size(max = 500) String motifDecision
    ) {
    }

    @GetMapping("/eligibles")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les documents éligibles à l'élimination, sous Legal Hold ou à échéance DUA <= 90j")
    public ResponseEntity<List<SaeEligibleDocumentItem>> listEligibleDocuments(
            @RequestParam(required = false) LocalDate referenceDate) {
        return ResponseEntity.ok(retentionService.listEligibleDocuments(referenceDate));
    }

    @PostMapping("/dua/evaluer")
    @PreAuthorize("hasAuthority('DELETE_DOCUMENT_GED')")
    @Operation(summary = "Évaluer les échéances DUA et marquer ELIMINABLE les archives échues hors Legal Hold")
    public ResponseEntity<Map<String, Integer>> evaluateDuaEligibility(
            @RequestParam(required = false) LocalDate referenceDate,
            HttpServletRequest httpRequest) {
        int marked = retentionService.evaluateDuaEligibility(referenceDate, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("markedEliminableCount", marked));
    }

    @PostMapping("/legal-hold/{documentId}")
    @PreAuthorize("hasAuthority('DELETE_DOCUMENT_GED')")
    @Operation(summary = "Activer ou lever le gel juridique Legal Hold sur un document et ses versions WORM")
    public ResponseEntity<SaeEligibleDocumentItem> setLegalHold(
            @PathVariable UUID documentId,
            @Valid @RequestBody LegalHoldRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(retentionService.setLegalHold(
                documentId, Boolean.TRUE.equals(request.enabled()), request.motif(), httpRequest.getRemoteAddr()));
    }

    @GetMapping("/bordereaux")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les bordereaux d'élimination SAE Maker-Checker")
    public ResponseEntity<List<EliminationBordereauSummary>> listBordereaux() {
        return ResponseEntity.ok(retentionService.listBordereaux());
    }

    @GetMapping("/bordereaux/{bordereauId}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter le détail et la liste des pièces d'un bordereau d'élimination")
    public ResponseEntity<EliminationBordereauDetail> getBordereau(@PathVariable UUID bordereauId) {
        return ResponseEntity.ok(retentionService.getBordereauDetail(bordereauId));
    }

    @PostMapping("/bordereaux/proposer")
    @PreAuthorize("hasAuthority('DELETE_DOCUMENT_GED')")
    @Operation(summary = "Proposer (Maker) un bordereau d'élimination pour des documents ELIMINABLE")
    public ResponseEntity<EliminationBordereauDetail> proposeElimination(
            @Valid @RequestBody ProposeEliminationRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(retentionService.proposerElimination(
                request.documentIds(), request.motif(), httpRequest.getRemoteAddr()));
    }

    @PostMapping("/bordereaux/{bordereauId}/decider")
    @PreAuthorize("hasAuthority('DELETE_DOCUMENT_GED')")
    @Operation(summary = "Approuver et purger ou rejeter (Checker != Maker) un bordereau d'élimination")
    public ResponseEntity<EliminationBordereauDetail> decideElimination(
            @PathVariable UUID bordereauId,
            @Valid @RequestBody DecideEliminationRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(retentionService.deciderElimination(
                bordereauId, Boolean.TRUE.equals(request.approuver()), request.motifDecision(), httpRequest.getRemoteAddr()));
    }

    @GetMapping(value = "/bordereaux/{bordereauId}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Télécharger le certificat / bordereau d'élimination PDF NF Z42-013 avec QR code")
    public ResponseEntity<byte[]> downloadBordereauPdf(@PathVariable UUID bordereauId) {
        byte[] pdf = retentionService.generateBordereauPdf(bordereauId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"bordereau-elimination-" + bordereauId + ".pdf\"")
                .header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}
