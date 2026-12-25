package com.sodepa.erp.ged.core.presentation.rest;

import com.sodepa.erp.ged.core.application.GedTemplateMergeService;
import com.sodepa.erp.ged.core.application.GedTypeDocumentService;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.TypeDocumentResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.UpsertTypeDocumentRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;

/**
 * Contrôleur REST d'administration paramétrable des types de documents GED.
 */
@RestController
@RequestMapping({"/api/ged/types", "/api/v1/ged/types"})
@RequiredArgsConstructor
@Tag(name = "GED — Types de documents", description = "Paramétrage dynamique des types, schémas JSON Schema, masques chrono et DUA")
public class GedTypeDocumentController {

    private final GedTypeDocumentService typeDocumentService;
    private final GedTemplateMergeService templateMergeService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les types de documents configurés")
    public ResponseEntity<List<TypeDocumentResponse>> listTypes(
            @RequestParam(defaultValue = "false") boolean includeInactive) {
        return ResponseEntity.ok(
                typeDocumentService.listTypes(includeInactive).stream().map(TypeDocumentResponse::from).toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter un type de document par son identifiant")
    public ResponseEntity<TypeDocumentResponse> getType(@PathVariable UUID id) {
        return ResponseEntity.ok(TypeDocumentResponse.from(typeDocumentService.getById(id)));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Créer un nouveau type de document paramétrable")
    public ResponseEntity<TypeDocumentResponse> createType(
            @Valid @RequestBody UpsertTypeDocumentRequest req,
            HttpServletRequest httpRequest) {
        var created = typeDocumentService.createType(toCommand(req), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(TypeDocumentResponse.from(created));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Mettre à jour un type de document existant")
    public ResponseEntity<TypeDocumentResponse> updateType(
            @PathVariable UUID id,
            @Valid @RequestBody UpsertTypeDocumentRequest req,
            HttpServletRequest httpRequest) {
        var updated = typeDocumentService.updateType(id, toCommand(req), httpRequest.getRemoteAddr());
        return ResponseEntity.ok(TypeDocumentResponse.from(updated));
    }

    @PostMapping(value = "/{id}/modele", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ADMIN_GED_TYPES')")
    @Operation(summary = "Téléverser un modèle bureautique (.docx / .xlsx) associé au type de document")
    public ResponseEntity<TypeDocumentResponse> uploadTemplate(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            HttpServletRequest httpRequest) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new GedValidationException("Le fichier modèle (.docx ou .xlsx) est obligatoire.");
        }
        try (InputStream in = file.getInputStream()) {
            var updated = templateMergeService.uploadTypeTemplate(
                    id, file.getOriginalFilename(), in, httpRequest.getRemoteAddr());
            return ResponseEntity.ok(TypeDocumentResponse.from(updated));
        }
    }

    private static GedTypeDocumentService.UpsertTypeDocumentCommand toCommand(UpsertTypeDocumentRequest req) {
        return new GedTypeDocumentService.UpsertTypeDocumentCommand(
                req.code(),
                req.libelle(),
                req.famille(),
                req.patternChrono(),
                req.metadataSchema(),
                req.workflowDefId(),
                req.confidentialiteDefaut(),
                req.duaAnnees(),
                req.sortFinal(),
                req.signatureRequise(),
                req.pdfaObligatoire(),
                req.modeleS3Key(),
                req.actif(),
                req.motifDoublon()
        );
    }
}
