package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedOcrProcessingService;
import com.sodepa.erp.ged.core.application.GedOcrProcessingService.OcrVersionStatusResponse;
import com.sodepa.erp.ged.core.application.GedSearchService;
import com.sodepa.erp.ged.core.application.GedSearchService.SearchPageResult;
import com.sodepa.erp.ged.core.application.GedStorageSnapshotScheduler;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * API REST interne de recherche plein texte filtrée par ACL, suivi/relance OCR
 * et administration d'index OpenSearch / snapshots stockage.
 */
@RestController
@RequestMapping({"/api/ged/search", "/api/v1/ged/search"})
@RequiredArgsConstructor
@Tag(name = "GED — Recherche & OCR", description = "Recherche plein texte filtrée ACL (OpenSearch/PostgreSQL), OCR Tesseract/Tika et snapshots")
public class GedSearchController {

    private final GedSearchService searchService;
    private final GedOcrProcessingService ocrProcessingService;
    private final GedStorageSnapshotScheduler snapshotScheduler;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Rechercher en plein texte avec highlighting et facettes, filtré strictement par ACL")
    public ResponseEntity<SearchPageResult> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String typeDocumentCode,
            @RequestParam(required = false) DocumentLifecycleStatus statutCycleVie,
            @RequestParam(required = false) ConfidentialityLevel confidentialite,
            @RequestParam(required = false) String statutOcr,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(searchService.searchInternal(
                q, typeDocumentCode, statutCycleVie, confidentialite, statutOcr, page, size));
    }

    @GetMapping("/ocr/{documentId}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter le statut d'extraction/OCR de chaque version d'un document")
    public ResponseEntity<List<OcrVersionStatusResponse>> getOcrStatus(
            @PathVariable UUID documentId,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ocrProcessingService.getDocumentOcrStatus(documentId, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/ocr/{documentId}/versions/{versionId}/retrigger")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Relancer l'extraction OCR sur une version documentaire")
    public ResponseEntity<OcrVersionStatusResponse> retriggerOcr(
            @PathVariable UUID documentId,
            @PathVariable UUID versionId,
            @RequestParam(defaultValue = "false") boolean sync,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(ocrProcessingService.retriggerOcr(
                documentId, versionId, sync, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/reindex")
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Réindexer l'ensemble des documents du tenant dans le moteur de recherche")
    public ResponseEntity<Map<String, Integer>> reindexTenant(HttpServletRequest httpRequest) {
        int count = searchService.reindexTenant(httpRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("indexedCount", count));
    }

    @PostMapping("/snapshots/run")
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Déclencher manuellement la capture de snapshots de stockage & OCR vers ClickHouse")
    public ResponseEntity<Map<String, Integer>> runSnapshots(
            @RequestParam(required = false) LocalDate date) {
        int emitted = snapshotScheduler.captureDailySnapshots(date != null ? date : LocalDate.now());
        return ResponseEntity.ok(Map.of("snapshotsEmitted", emitted));
    }
}
