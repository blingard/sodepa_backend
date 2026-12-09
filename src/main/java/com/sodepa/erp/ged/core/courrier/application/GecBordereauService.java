package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedChronoService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecBordereauEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecBordereauCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecBordereauRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.BordereauCourrierItemResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.BordereauResponse;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.GenerateBordereauRequest;
import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedTypeDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDossierRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedTypeDocumentRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service de génération, archivage dans le coffre GED et suivi de remise
 * des bordereaux de transmission GEC au format PDF + QR.
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class GecBordereauService {

    private static final Set<String> VALID_TYPES = Set.of("INTERNE", "EXTERNE", "DEPART", "TRANSMISSION");
    private static final Set<String> VALID_STATUTS_REMISE = Set.of(
            "GENERE", "EN_COURS_REMISE", "REMIS", "ACCUSE_RECEPTION", "ANNULE");

    private final GecBordereauRepository bordereauRepository;
    private final GecBordereauCourrierRepository bordereauCourrierRepository;
    private final GecCourrierRepository courrierRepository;
    private final GedTypeDocumentRepository typeRepository;
    private final GedDossierRepository dossierRepository;
    private final GedDocumentRepository documentRepository;
    private final GedChronoService chronoService;
    private final GedDocumentCoreService documentCoreService;
    private final GecPdfGeneratorService pdfGeneratorService;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GedProperties gedProperties;
    private final GecSupport support;

    @Transactional
    public BordereauResponse generateBordereau(GenerateBordereauRequest request, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (request == null || request.courrierIds() == null || request.courrierIds().isEmpty()) {
            throw new GedValidationException("Au moins un courrier doit être sélectionné pour générer un bordereau.");
        }
        String typeBordereau = normalizeType(request.typeBordereau());
        List<UUID> uniqueIds = new ArrayList<>(new LinkedHashSet<>(request.courrierIds()));

        List<GecCourrierEntity> courriers = courrierRepository.findAllByTenantIdAndIdIn(tenantId, uniqueIds);
        if (courriers.size() != uniqueIds.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Un ou plusieurs courriers sélectionnés sont introuvables.");
        }
        for (GecCourrierEntity courrier : courriers) {
            documentCoreService.enforceDocumentRight(actor, courrier.getDocument(), GedAclRight.READ,
                    "GEC_BORDEREAU_COURRIER_DENIED", clientIp);
        }

        String uniteDest = null;
        if (request.uniteDestinataireCode() != null && !request.uniteDestinataireCode().isBlank()) {
            uniteDest = support.validateActiveUnit(request.uniteDestinataireCode());
        } else if ("INTERNE".equals(typeBordereau)) {
            throw new GedValidationException("L'unité destinataire est obligatoire pour un bordereau interne.");
        }

        GedTypeDocumentEntity typeDoc = typeRepository.findByCodeIgnoreCase("BORDEREAU_TRANS")
                .orElseThrow(() -> new GedValidationException("Type GED BORDEREAU_TRANS manquant dans le référentiel."));

        String courrierUnit = gedProperties.getCourrier().getUniteCourrierCode();
        String numeroBordereau = chronoService.nextChrono(
                tenantId,
                typeDoc,
                uniteDest != null ? uniteDest : courrierUnit,
                LocalDate.now()
        );
        if (numeroBordereau.length() > 60) {
            numeroBordereau = numeroBordereau.substring(0, 60);
        }
        if (bordereauRepository.existsByNumeroBordereauIgnoreCase(numeroBordereau)) {
            throw new GedValidationException("Numéro de bordereau déjà attribué : " + numeroBordereau);
        }

        Instant now = Instant.now();
        UUID bordereauId = UUID.randomUUID();
        GecBordereauEntity draftEntity = GecBordereauEntity.builder()
                .id(bordereauId)
                .numeroBordereau(numeroBordereau)
                .typeBordereau(typeBordereau)
                .uniteDestinataireCode(uniteDest)
                .statutRemise("GENERE")
                .creePar(actor.userId())
                .genereLe(now)
                .build();

        String qrPayload = "SODEPA-GEC|BORDEREAU|" + numeroBordereau + "|" + bordereauId;
        byte[] pdfBytes = pdfGeneratorService.generateBordereauPdf(draftEntity, courriers, qrPayload);

        UUID folderId = dossierRepository.findByTenantIdAndCodeIgnoreCase(tenantId, "COURRIER")
                .map(GedDossierEntity::getId)
                .orElse(null);

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("numeroBordereau", numeroBordereau);
        metadata.put("nombreCourriers", courriers.size());
        if (uniteDest != null) {
            metadata.put("uniteDestinataire", uniteDest);
        }

        String safeFilename = numeroBordereau.replaceAll("[^A-Za-z0-9._-]+", "_") + ".pdf";
        GedDocumentCoreService.DocumentCreationResult pdfDoc = documentCoreService.creerDocumentModule(
                new GedDocumentCoreService.CreateDocumentCommand(
                        typeDoc.getId(),
                        null,
                        folderId,
                        "Bordereau de transmission " + numeroBordereau,
                        "Bordereau GEC (" + typeBordereau + ") regroupant " + courriers.size() + " courrier(s)",
                        courrierUnit,
                        ConfidentialityLevel.PUBLIC_INTERNE,
                        metadata,
                        "GEC_BORDEREAU",
                        bordereauId.toString(),
                        "DOCUMENT_PDF",
                        "Génération automatique bordereau PDF GEC"
                ),
                "MANAGE_GEC_COURRIER",
                numeroBordereau,
                typeDoc,
                safeFilename,
                new ByteArrayInputStream(pdfBytes),
                "GEC_BORDEREAU_PDF_ARCHIVED",
                clientIp
        );

        support.grantDocumentAclIfMissing(
                pdfDoc.document().getId(),
                GedPrincipalType.UNIT,
                courrierUnit,
                List.of(GedAclRight.READ, GedAclRight.DOWNLOAD),
                actor.userId(),
                now
        );
        if (uniteDest != null) {
            support.grantDocumentAclIfMissing(
                    pdfDoc.document().getId(),
                    GedPrincipalType.UNIT,
                    uniteDest,
                    List.of(GedAclRight.READ, GedAclRight.DOWNLOAD),
                    actor.userId(),
                    now
            );
        }

        draftEntity.setDocumentPdfId(pdfDoc.document().getId());
        GecBordereauEntity saved = bordereauRepository.save(draftEntity);

        for (GecCourrierEntity c : courriers) {
            bordereauCourrierRepository.save(GecBordereauCourrierEntity.builder()
                    .id(UUID.randomUUID())
                    .bordereau(saved)
                    .courrier(c)
                    .build());
        }

        auditChainService.record(
                tenantId,
                pdfDoc.document().getId(),
                pdfDoc.versionInitiale().getId(),
                "GEC_BORDEREAU_GENERATED",
                actor.userId(),
                support.safeActorUsername(actor),
                courrierUnit,
                ConfidentialityLevel.PUBLIC_INTERNE,
                pdfDoc.document().getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "bordereauId", saved.getId().toString(),
                        "numeroBordereau", numeroBordereau,
                        "nombreCourriers", courriers.size()
                )
        );

        return BordereauResponse.from(saved, toItemResponses(courriers));
    }

    @Transactional(readOnly = true)
    public List<BordereauResponse> listBordereaux() {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);

        List<GecBordereauEntity> raw = bordereauRepository.findAllByTenantIdOrderByGenereLeDesc(tenantId);
        if (raw.isEmpty()) {
            return List.of();
        }

        List<GecBordereauEntity> visible = new ArrayList<>();
        for (GecBordereauEntity b : raw) {
            GedDocumentEntity pdfDoc = b.getDocumentPdfId() != null
                    ? documentRepository.findByTenantIdAndId(tenantId, b.getDocumentPdfId()).orElse(null)
                    : null;
            if (pdfDoc != null && documentCoreService.hasDocumentRight(actor, pdfDoc, GedAclRight.READ)) {
                visible.add(b);
            }
        }
        if (visible.isEmpty()) {
            return List.of();
        }

        List<UUID> visibleIds = visible.stream().map(GecBordereauEntity::getId).toList();
        Map<UUID, List<BordereauCourrierItemResponse>> itemsMap = new HashMap<>();
        for (GecBordereauCourrierEntity link : bordereauCourrierRepository.findByBordereauIdInAndTenantId(visibleIds, tenantId)) {
            GecCourrierEntity c = link.getCourrier();
            itemsMap.computeIfAbsent(link.getBordereau().getId(), k -> new ArrayList<>())
                    .add(toItemResponse(c));
        }

        return visible.stream()
                .map(b -> BordereauResponse.from(b, itemsMap.getOrDefault(b.getId(), List.of())))
                .toList();
    }

    @Transactional
    public BordereauResponse updateRemiseStatut(UUID bordereauId, String rawStatut, String clientIp) {
        identityPort.requirePermission("MANAGE_GEC_COURRIER");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (rawStatut == null || rawStatut.isBlank()) {
            throw new GedValidationException("Le statut de remise du bordereau est obligatoire.");
        }
        String newStatut = rawStatut.trim().toUpperCase(Locale.ROOT);
        if (!VALID_STATUTS_REMISE.contains(newStatut)) {
            throw new GedValidationException("Statut de remise invalide : " + newStatut);
        }

        GecBordereauEntity bordereau = bordereauRepository.findByIdAndTenantId(bordereauId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Bordereau introuvable."));

        GedDocumentEntity pdfDoc = documentRepository.findByTenantIdAndId(tenantId, bordereau.getDocumentPdfId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document PDF du bordereau introuvable."));
        documentCoreService.enforceDocumentRight(actor, pdfDoc, GedAclRight.READ,
                "GEC_BORDEREAU_REMISE_DENIED", clientIp);

        bordereau.setStatutRemise(newStatut);
        GecBordereauEntity saved = bordereauRepository.save(bordereau);

        List<BordereauCourrierItemResponse> items = bordereauCourrierRepository
                .findByBordereauIdAndTenantId(bordereauId, tenantId)
                .stream()
                .map(link -> toItemResponse(link.getCourrier()))
                .toList();

        auditChainService.record(
                tenantId,
                pdfDoc.getId(),
                pdfDoc.getVersionCouranteId(),
                "GEC_BORDEREAU_REMISE_UPDATED",
                actor.userId(),
                support.safeActorUsername(actor),
                bordereau.getUniteDestinataireCode(),
                pdfDoc.getNiveauConfidentialite(),
                pdfDoc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("bordereauId", saved.getId().toString(), "statutRemise", newStatut)
        );

        return BordereauResponse.from(saved, items);
    }

    private static List<BordereauCourrierItemResponse> toItemResponses(List<GecCourrierEntity> courriers) {
        return courriers.stream().map(GecBordereauService::toItemResponse).toList();
    }

    private static BordereauCourrierItemResponse toItemResponse(GecCourrierEntity c) {
        return new BordereauCourrierItemResponse(
                c.getId(),
                c.getNumeroRegistre(),
                c.getDocument().getTitre(),
                c.getSens(),
                c.getPriorite(),
                c.getCorrespondant() != null ? c.getCorrespondant().getRaisonSociale() : null
        );
    }

    private static String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new GedValidationException("Le type de bordereau est obligatoire.");
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        if (!VALID_TYPES.contains(norm)) {
            throw new GedValidationException("Type de bordereau non supporté : " + norm);
        }
        return norm;
    }
}
