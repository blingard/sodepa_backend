package com.sodepa.erp.ged.core.courrier.presentation.rest;

import com.sodepa.erp.ged.core.courrier.application.GecCourrierService;
import com.sodepa.erp.ged.core.courrier.application.GecImputationService;
import com.sodepa.erp.ged.core.courrier.application.GecKpiService;
import com.sodepa.erp.ged.core.courrier.application.GecPdfGeneratorService;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierBannetteListResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierDetailResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CourrierKpiDashboardResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateImputationRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GecBannetteType;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.ImputationNodeResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.UpdateCourrierStatutRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.UpdateImputationStatutRequest;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.CourrierSens;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * API REST principale du Service Courrier (GEC) : registres, bannettes, imputations arborescentes,
 * création de réponse liée Arrivée ↔ Départ, étiquettes QR 100×50 mm et KPIs ClickHouse SLA.
 */
@RestController
@RequestMapping({"/api/ged/courrier/courriers", "/api/v1/ged/courrier/courriers"})
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
@Tag(name = "GEC — Courriers & Imputations", description = "Gestion électronique du courrier SODEPA")
public class GecCourrierController {

    private final GecCourrierService courrierService;
    private final GecImputationService imputationService;
    private final GecPdfGeneratorService pdfGeneratorService;
    private final GecKpiService kpiService;

    @GetMapping
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Lister les courriers d'une bannette métier avec compteurs ACL-filtrés")
    public ResponseEntity<CourrierBannetteListResponse> listByBannette(
            @RequestParam(defaultValue = "TOUS") GecBannetteType bannette,
            @RequestParam(required = false) CourrierSens sens,
            @RequestParam(required = false) String q) {
        return ResponseEntity.ok(courrierService.listByBannette(bannette, sens, q));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter le détail complet d'un courrier, son arbre d'imputations et ses annexes")
    public ResponseEntity<CourrierDetailResponse> getDetail(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(courrierService.getDetail(id, httpRequest.getRemoteAddr()));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Enregistrer un courrier Arrivée, Départ ou Interne avec pièce principale et annexes")
    public ResponseEntity<CourrierDetailResponse> createCourrier(
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "annexes", required = false) List<MultipartFile> annexes,
            @RequestParam CourrierSens sens,
            @RequestParam String titre,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) UUID dossierId,
            @RequestParam(required = false) UUID correspondantId,
            @RequestParam(required = false) String uniteEmettriceCode,
            @RequestParam(required = false) String uniteDestinataireCode,
            @RequestParam(required = false) String canal,
            @RequestParam(required = false) String priorite,
            @RequestParam(required = false) ConfidentialityLevel niveauConfidentialite,
            @RequestParam(required = false) String referenceExterne,
            @RequestParam(required = false) LocalDate dateCourrier,
            @RequestParam(required = false) LocalDate dateReceptionEnvoi,
            @RequestParam(required = false) LocalDate dateEcheanceSla,
            @RequestParam(required = false) UUID courrierLieId,
            @RequestParam(defaultValue = "true") boolean finaliserEnregistrement,
            @RequestParam(defaultValue = "false") boolean pretPourSignature,
            HttpServletRequest httpRequest) throws IOException {
        var cmd = toCommand(
                sens, titre, description, dossierId, correspondantId, uniteEmettriceCode, uniteDestinataireCode,
                canal, priorite, niveauConfidentialite, referenceExterne, dateCourrier, dateReceptionEnvoi,
                dateEcheanceSla, courrierLieId, finaliserEnregistrement, pretPourSignature, file, annexes);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courrierService.enregistrerCourrier(cmd, httpRequest.getRemoteAddr()));
    }

    @PostMapping("/{id}/valider-enregistrement")
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Finaliser la saisie d'un courrier numérisé et le basculer vers 'À imputer'")
    public ResponseEntity<CourrierDetailResponse> validerEnregistrement(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(courrierService.validerEnregistrement(id, httpRequest.getRemoteAddr()));
    }

    @PatchMapping("/{id}/statut")
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Mettre à jour le statut de traitement d'un courrier (ex. PRET_EXPEDITION, EXPEDIE, CLOTURE)")
    public ResponseEntity<CourrierDetailResponse> updateStatut(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCourrierStatutRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(courrierService.updateStatutTraitement(id, request.statutTraitement(), httpRequest.getRemoteAddr()));
    }

    @PostMapping("/{id}/imputations")
    @PreAuthorize("hasAuthority('IMPUTER_COURRIER_GEC')")
    @Operation(summary = "Créer une imputation ou sous-imputation arborescente sur un courrier avec propagation ACL")
    public ResponseEntity<ImputationNodeResponse> imputer(
            @PathVariable UUID id,
            @Valid @RequestBody CreateImputationRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(imputationService.imputer(id, request, httpRequest.getRemoteAddr()));
    }

    @PatchMapping("/{id}/imputations/{imputationId}/statut")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Mettre à jour le statut d'exécution d'une imputation (EN_COURS, TRAITEE, ANNULEE)")
    public ResponseEntity<ImputationNodeResponse> updateImputationStatut(
            @PathVariable UUID id,
            @PathVariable UUID imputationId,
            @Valid @RequestBody UpdateImputationStatutRequest request,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(imputationService.updateStatut(id, imputationId, request.statut(), httpRequest.getRemoteAddr()));
    }

    @PostMapping(value = "/{id}/reponse", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('MANAGE_GEC_COURRIER')")
    @Operation(summary = "Enregistrer un Courrier Départ en réponse liée à un Courrier Arrivée")
    public ResponseEntity<CourrierDetailResponse> createReponse(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestPart(value = "annexes", required = false) List<MultipartFile> annexes,
            @RequestParam String titre,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) UUID dossierId,
            @RequestParam(required = false) UUID correspondantId,
            @RequestParam(required = false) String uniteEmettriceCode,
            @RequestParam(required = false) String uniteDestinataireCode,
            @RequestParam(required = false) String canal,
            @RequestParam(required = false) String priorite,
            @RequestParam(required = false) ConfidentialityLevel niveauConfidentialite,
            @RequestParam(required = false) String referenceExterne,
            @RequestParam(required = false) LocalDate dateCourrier,
            @RequestParam(required = false) LocalDate dateReceptionEnvoi,
            @RequestParam(required = false) LocalDate dateEcheanceSla,
            @RequestParam(defaultValue = "true") boolean pretPourSignature,
            HttpServletRequest httpRequest) throws IOException {
        var cmd = toCommand(
                CourrierSens.DEPART, titre, description, dossierId, correspondantId, uniteEmettriceCode, uniteDestinataireCode,
                canal, priorite, niveauConfidentialite, referenceExterne, dateCourrier, dateReceptionEnvoi,
                dateEcheanceSla, id, true, pretPourSignature, file, annexes);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courrierService.creerReponse(id, cmd, httpRequest.getRemoteAddr()));
    }

    @GetMapping(value = "/{id}/etiquette-pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Télécharger l'étiquette d'enregistrement 100×50 mm avec QR code au format PDF")
    public ResponseEntity<byte[]> downloadEtiquettePdf(
            @PathVariable UUID id,
            HttpServletRequest httpRequest) {
        GecCourrierEntity courrier = courrierService.loadReadableCourrier(id, httpRequest.getRemoteAddr());
        String qrPayload = "SODEPA-GEC|" + courrier.getNumeroRegistre() + "|" + courrier.getId();
        byte[] pdfBytes = pdfGeneratorService.generateEtiquetteCourrierPdf(courrier, qrPayload);
        String filename = "etiquette-" + courrier.getNumeroRegistre().replaceAll("[^A-Za-z0-9._-]+", "_") + ".pdf";
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(filename).build().toString())
                .body(pdfBytes);
    }

    @GetMapping("/kpis")
    @PreAuthorize("hasAuthority('VIEW_DOCUMENT_GED')")
    @Operation(summary = "Consulter les indicateurs SLA du Service Courrier (ClickHouse avec bascule PostgreSQL)")
    public ResponseEntity<CourrierKpiDashboardResponse> getKpis(
            @RequestParam(required = false) String uniteCode,
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(kpiService.getDashboard(uniteCode, limit));
    }

    private static GecCourrierService.RegisterCourrierCommand toCommand(
            CourrierSens sens,
            String titre,
            String description,
            UUID dossierId,
            UUID correspondantId,
            String uniteEmettriceCode,
            String uniteDestinataireCode,
            String canal,
            String priorite,
            ConfidentialityLevel niveauConfidentialite,
            String referenceExterne,
            LocalDate dateCourrier,
            LocalDate dateReceptionEnvoi,
            LocalDate dateEcheanceSla,
            UUID courrierLieId,
            boolean finaliserEnregistrement,
            boolean pretPourSignature,
            MultipartFile mainFile,
            List<MultipartFile> annexFiles
    ) throws IOException {
        if (mainFile == null || mainFile.isEmpty()) {
            throw new GedValidationException("La pièce principale du courrier est obligatoire.");
        }
        List<GecCourrierService.AnnexUpload> annexUploads = new ArrayList<>();
        if (annexFiles != null) {
            for (MultipartFile annex : annexFiles) {
                if (annex != null && !annex.isEmpty()) {
                    annexUploads.add(new GecCourrierService.AnnexUpload(
                            annex.getOriginalFilename(),
                            annex.getBytes()
                    ));
                }
            }
        }
        return new GecCourrierService.RegisterCourrierCommand(
                sens, titre, description, dossierId, correspondantId, uniteEmettriceCode,
                uniteDestinataireCode, canal, priorite, niveauConfidentialite, referenceExterne,
                dateCourrier, dateReceptionEnvoi, dateEcheanceSla, courrierLieId,
                finaliserEnregistrement, pretPourSignature, mainFile.getOriginalFilename(), mainFile.getBytes(),
                annexUploads
        );
    }
}
