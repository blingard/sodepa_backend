package com.sodepa.erp.ged.core.presentation.rest;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.application.GedFileSecurityValidator;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.AddLinkRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.AuditEventResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.DocumentResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.LinkResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.PublishPublicRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.RestoreVersionRequest;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.VersionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Contrôleur REST principal du noyau GED v2 (documents logiques, versionnage MinIO, liens et publication externe).
 */
@RestController
@RequestMapping({"/api/ged/v2/documents", "/api/v1/ged/v2/documents"})
@RequiredArgsConstructor
@Tag(name = "GED v2 — Documents & Versions", description = "Gestion paramétrable des documents, double versionnage MinIO, ACL et liens métier")
public class GedDocumentV2Controller {

    private final GedDocumentCoreService documentService;
    private final ObjectMapper objectMapper;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Créer un document logique et déposer sa version initiale v0.1 dans MinIO")
    public ResponseEntity<DocumentResponse> createDocument(
            @RequestPart("file") MultipartFile file,
            @RequestParam String titre,
            @RequestParam(required = false) UUID typeDocumentId,
            @RequestParam(required = false) String typeDocumentCode,
            @RequestParam(required = false) UUID dossierId,
            @RequestParam(required = false) String uniteEmettriceCode,
            @RequestParam(required = false) ConfidentialityLevel niveauConfidentialite,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String metadonneesJson,
            @RequestParam(required = false) String typeCibleLien,
            @RequestParam(required = false) String cibleIdLien,
            @RequestParam(required = false) String roleLien,
            @RequestParam(required = false) String commentaireVersion,
            HttpServletRequest httpRequest) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new GedValidationException("Le fichier initial est obligatoire.");
        }
        Map<String, Object> metadata = parseMetadataJson(metadonneesJson);
        try (InputStream in = file.getInputStream()) {
            var res = documentService.creerDocument(
                    new GedDocumentCoreService.CreateDocumentCommand(
                            typeDocumentId, typeDocumentCode, dossierId, titre, description,
                            uniteEmettriceCode, niveauConfidentialite, metadata,
                            typeCibleLien, cibleIdLien, roleLien, commentaireVersion
                    ),
                    file.getOriginalFilename(),
                    in,
                    httpRequest.getRemoteAddr()
            );
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(DocumentResponse.from(res.document(), res.duplicateDocumentIds()));
        }
    }

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les documents accessibles à l'utilisateur courant selon ses ACL")
    public ResponseEntity<List<DocumentResponse>> listDocuments(
            @RequestParam(required = false) UUID dossierId,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(
                documentService.listerDocuments(dossierId, limit).stream()
                        .map(d -> DocumentResponse.from(d, List.of()))
                        .toList());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter les métadonnées d'un document (filtré par ACL et audité)")
    public ResponseEntity<DocumentResponse> getDocument(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                DocumentResponse.from(documentService.consulterDocument(id, httpRequest.getRemoteAddr()), List.of()));
    }

    @GetMapping("/cibles/{typeCible}/{cibleId}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les documents GED rattachés à une entité métier cible")
    public ResponseEntity<List<DocumentResponse>> listByTarget(
            @PathVariable String typeCible,
            @PathVariable String cibleId) {
        return ResponseEntity.ok(
                documentService.listerDocumentsParCible(typeCible, cibleId).stream()
                        .map(d -> DocumentResponse.from(d, List.of()))
                        .toList());
    }

    @PostMapping(value = "/{id}/versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Déposer une nouvelle version mineure sur un document éditable")
    public ResponseEntity<VersionResponse> uploadNewVersion(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String commentaire,
            HttpServletRequest httpRequest) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new GedValidationException("Le fichier de version est obligatoire.");
        }
        try (InputStream in = file.getInputStream()) {
            var created = documentService.deposerNouvelleVersion(
                    id, file.getOriginalFilename(), in, commentaire, httpRequest.getRemoteAddr());
            return ResponseEntity.status(HttpStatus.CREATED).body(VersionResponse.from(created));
        }
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister l'historique complet des versions d'un document")
    public ResponseEntity<List<VersionResponse>> listVersions(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                documentService.listerVersions(id, httpRequest.getRemoteAddr()).stream()
                        .map(VersionResponse::from)
                        .toList());
    }

    @PostMapping("/{id}/versions/{versionId}/restaurer")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Restaurer une ancienne version sans altérer l'historique")
    public ResponseEntity<VersionResponse> restoreVersion(
            @PathVariable UUID id,
            @PathVariable UUID versionId,
            @RequestBody(required = false) @Valid RestoreVersionRequest req,
            HttpServletRequest httpRequest) {
        String commentaire = req != null ? req.commentaire() : null;
        var restored = documentService.restaurerVersion(id, versionId, commentaire, httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(VersionResponse.from(restored));
    }

    @GetMapping("/{id}/download")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Télécharger la version courante ou une version précise d'un document")
    public ResponseEntity<InputStreamResource> downloadVersion(
            @PathVariable UUID id,
            @RequestParam(required = false) UUID versionId,
            HttpServletRequest httpRequest) {
        var handle = documentService.telechargerVersion(id, versionId, httpRequest.getRemoteAddr());
        String safeName = GedFileSecurityValidator.sanitizeFilename(handle.version().getNomFichier());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(handle.version().getMimeType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(safeName).build());
        headers.setContentLength(handle.contentLength());
        headers.add("X-Content-Type-Options", "nosniff");
        headers.add("X-Ged-Watermarked", Boolean.toString(handle.watermarked()));
        headers.setCacheControl("no-store");

        return ResponseEntity.ok().headers(headers).body(new InputStreamResource(handle.stream()));
    }

    @PostMapping("/{id}/liens")
    @PreAuthorize("hasAuthority('ARCHIVE_DOCUMENT_GED')")
    @Operation(summary = "Associer un lien métier transverse au document GED")
    public ResponseEntity<LinkResponse> addLink(
            @PathVariable UUID id,
            @Valid @RequestBody AddLinkRequest req,
            HttpServletRequest httpRequest) {
        var saved = documentService.ajouterLien(
                id, req.typeCible(), req.cibleId(), req.roleLien(), httpRequest.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(LinkResponse.from(saved));
    }

    @GetMapping("/{id}/audit")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter le journal d'audit chaîné SHA-256 du document")
    public ResponseEntity<List<AuditEventResponse>> getAuditTrail(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "50") int limit,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                documentService.listerAuditDocument(id, limit, httpRequest.getRemoteAddr()).stream()
                        .map(AuditEventResponse::from)
                        .toList());
    }

    @PostMapping("/{id}/publier-externe")
    @PreAuthorize("hasAuthority('PUBLISH_PUBLIC_GED')")
    @Operation(summary = "Publier un document PUBLIC_EXTERNE validé (PDF/A-2b) sur le portail public")
    public ResponseEntity<DocumentResponse> publishExternal(
            @PathVariable UUID id,
            @RequestBody(required = false) @Valid PublishPublicRequest req,
            HttpServletRequest httpRequest) {
        String slug = req != null ? req.publicSlug() : null;
        var saved = documentService.publierExterne(id, slug, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    @DeleteMapping("/{id}/publier-externe")
    @PreAuthorize("hasAuthority('PUBLISH_PUBLIC_GED')")
    @Operation(summary = "Retirer immédiatement un document du portail public externe")
    public ResponseEntity<DocumentResponse> unpublishExternal(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        var saved = documentService.retirerPublicationExterne(id, httpRequest.getRemoteAddr());
        return ResponseEntity.ok(DocumentResponse.from(saved, List.of()));
    }

    private Map<String, Object> parseMetadataJson(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(rawJson, new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new GedValidationException("Format JSON invalide pour 'metadonneesJson'.", ex);
        }
    }
}
