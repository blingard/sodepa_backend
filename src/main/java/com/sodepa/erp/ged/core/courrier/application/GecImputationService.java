package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedAuditChainService;
import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecImputationEntity;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecCourrierRepository;
import com.sodepa.erp.ged.core.courrier.infrastructure.repo.GecImputationRepository;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.CreateImputationRequest;
import com.sodepa.erp.ged.core.courrier.presentation.dto.GecDtos.ImputationNodeResponse;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.domain.ImputationActionType;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentLienEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentLienRepository;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Service de gestion des imputations et sous-imputations arborescentes sur courriers GEC.
 * Valide l'existence des unités et postes via {@code GedDirectoryPort}, propage automatiquement
 * les droits ACL GED aux destinataires et notifie les services concernés sans blocage.
 */
@Service
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class GecImputationService {

    private static final List<GedAclRight> BASE_READ_RIGHTS = List.of(
            GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.COMMENT);
    private static final List<GedAclRight> ACTION_WRITE_RIGHTS = List.of(
            GedAclRight.READ, GedAclRight.DOWNLOAD, GedAclRight.COMMENT, GedAclRight.WRITE);

    private static final Set<String> VALID_IMPUTATION_STATUSES = Set.of(
            "EN_ATTENTE", "EN_COURS", "TRAITEE", "ANNULEE");

    private final GecCourrierRepository courrierRepository;
    private final GecImputationRepository imputationRepository;
    private final GedDocumentLienRepository lienRepository;
    private final GedDocumentCoreService documentCoreService;
    private final GedIdentityPort identityPort;
    private final GedAuditChainService auditChainService;
    private final GecSupport support;

    @Transactional
    public ImputationNodeResponse imputer(UUID courrierId, CreateImputationRequest request, String clientIp) {
        identityPort.requirePermission("IMPUTER_COURRIER_GEC");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = support.resolveTenant(actor);

        if (request == null || request.typeAction() == null) {
            throw new GedValidationException("Les paramètres d'imputation sont obligatoires.");
        }

        GecCourrierEntity courrier = courrierRepository.findDetailedByIdAndTenantId(courrierId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Courrier introuvable."));

        GedDocumentEntity doc = courrier.getDocument();
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "GEC_IMPUTATION_DENIED", clientIp);

        GecImputationEntity parent = null;
        if (request.parentImputationId() != null) {
            parent = imputationRepository.findByIdAndTenantId(request.parentImputationId(), tenantId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Imputation parente introuvable."));
            if (!parent.getCourrier().getId().equals(courrierId)) {
                throw new GedValidationException("L'imputation parente n'appartient pas à ce courrier.");
            }
            if ("ANNULEE".equals(parent.getStatut())) {
                throw new GedValidationException("Impossible de sous-imputer à partir d'une imputation annulée.");
            }
        }

        String validUnitCode = support.validateActiveUnit(request.uniteDestinataireCode());
        String validPosteCode = support.validateActivePoste(request.posteDestinataireCode(), validUnitCode);

        LocalDate echeance = request.dateEcheance() != null ? request.dateEcheance() : courrier.getDateEcheanceSla();
        if (echeance != null && courrier.getDateReceptionEnvoi() != null && echeance.isBefore(courrier.getDateReceptionEnvoi())) {
            throw new GedValidationException("L'échéance d'imputation ne peut pas précéder la date de réception/envoi.");
        }

        List<GecImputationEntity> existing = imputationRepository.findByCourrierIdAndTenantIdOrderByCreeLeAsc(courrierId, tenantId);
        Instant now = Instant.now();

        GecImputationEntity entity = imputationRepository.save(GecImputationEntity.builder()
                .id(UUID.randomUUID())
                .courrier(courrier)
                .parentImputation(parent)
                .emetteurId(actor.userId())
                .uniteDestinataireCode(validUnitCode)
                .posteDestinataireCode(validPosteCode)
                .typeAction(request.typeAction())
                .instruction(request.instruction() != null ? request.instruction().trim() : null)
                .dateEcheance(echeance)
                .statut("EN_ATTENTE")
                .creeLe(now)
                .traiteeLe(null)
                .build());

        // Propagation ACL sur le document principal et ses annexes liées
        boolean grantWrite = request.typeAction() == ImputationActionType.POUR_ACTION
                || request.typeAction() == ImputationActionType.URGENT;
        List<GedAclRight> rights = grantWrite ? ACTION_WRITE_RIGHTS : BASE_READ_RIGHTS;

        support.grantDocumentAclIfMissing(doc.getId(), GedPrincipalType.UNIT, validUnitCode, rights, actor.userId(), now);
        if (validPosteCode != null) {
            support.grantDocumentAclIfMissing(doc.getId(), GedPrincipalType.POSTE, validPosteCode, rights, actor.userId(), now);
        }
        List<GedDocumentLienEntity> annexes = lienRepository.findByTypeCibleAndCibleId("GEC_COURRIER", courrier.getId().toString());
        for (GedDocumentLienEntity lien : annexes) {
            if ("ANNEXE_COURRIER".equals(lien.getRoleLien())) {
                UUID annexDocId = lien.getDocument().getId();
                support.grantDocumentAclIfMissing(annexDocId, GedPrincipalType.UNIT, validUnitCode, rights, actor.userId(), now);
                if (validPosteCode != null) {
                    support.grantDocumentAclIfMissing(annexDocId, GedPrincipalType.POSTE, validPosteCode, rights, actor.userId(), now);
                }
            }
        }

        if ("A_ENREGISTRER".equals(courrier.getStatutTraitement())
                || "ENREGISTRE".equals(courrier.getStatutTraitement())) {
            courrier.setStatutTraitement("EN_COURS_IMPUTATION");
            courrierRepository.save(courrier);
        }

        Double delaiImputationH = existing.isEmpty() && doc.getCreeLe() != null
                ? Math.max(0.0, Duration.between(doc.getCreeLe(), now).toMinutes() / 60.0)
                : null;
        support.recordCourrierMetricSafe(courrier, validUnitCode, "IMPUTE", delaiImputationH, null);

        String targetDisplay = validPosteCode != null
                ? validUnitCode + " (" + validPosteCode + ")"
                : "Unité " + validUnitCode;
        support.sendNotificationSafe(
                targetDisplay,
                "Imputation courrier " + courrier.getNumeroRegistre() + " [" + request.typeAction().name() + "]",
                "Courrier « " + doc.getTitre() + " » imputé à " + targetDisplay
                        + (echeance != null ? " — Échéance : " + echeance : ""),
                "GEC_COURRIER_IMPUTED",
                courrier.getId(),
                Map.of(
                        "numeroRegistre", courrier.getNumeroRegistre(),
                        "uniteDestinataire", validUnitCode,
                        "typeAction", request.typeAction().name()
                ),
                "IMP-" + entity.getId()
        );

        auditChainService.record(
                tenantId,
                doc.getId(),
                doc.getVersionCouranteId(),
                parent == null ? "GEC_IMPUTATION_CREATED" : "GEC_SOUS_IMPUTATION_CREATED",
                actor.userId(),
                support.safeActorUsername(actor),
                validUnitCode,
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of(
                        "courrierId", courrier.getId().toString(),
                        "imputationId", entity.getId().toString(),
                        "uniteDestinataire", validUnitCode,
                        "posteDestinataire", validPosteCode == null ? "" : validPosteCode,
                        "typeAction", request.typeAction().name()
                )
        );

        return ImputationNodeResponse.from(entity, List.of());
    }

    @Transactional
    public ImputationNodeResponse updateStatut(
            UUID courrierId,
            UUID imputationId,
            String rawStatut,
            String clientIp
    ) {
        GedActor actor = support.requireAnyPermission(
                identityPort, "VIEW_DOCUMENT_GED", "MANAGE_GEC_COURRIER", "IMPUTER_COURRIER_GEC");
        String tenantId = support.resolveTenant(actor);

        if (rawStatut == null || rawStatut.isBlank()) {
            throw new GedValidationException("Le nouveau statut d'imputation est obligatoire.");
        }
        String newStatut = rawStatut.trim().toUpperCase(Locale.ROOT);
        if (!VALID_IMPUTATION_STATUSES.contains(newStatut)) {
            throw new GedValidationException("Statut d'imputation invalide : " + newStatut);
        }

        GecImputationEntity entity = imputationRepository.findByIdAndTenantId(imputationId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Imputation introuvable."));
        if (!entity.getCourrier().getId().equals(courrierId)) {
            throw new GedValidationException("Cette imputation n'appartient pas au courrier demandé.");
        }

        GedDocumentEntity doc = entity.getCourrier().getDocument();
        documentCoreService.enforceDocumentRight(actor, doc, GedAclRight.READ, "GEC_IMPUTATION_UPDATE_DENIED", clientIp);

        boolean isRecipient = actor.unitCodes().contains(entity.getUniteDestinataireCode())
                || (entity.getPosteDestinataireCode() != null && actor.posteCodes().contains(entity.getPosteDestinataireCode()));
        boolean isEmitter = actor.userId() != null && actor.userId().equals(entity.getEmetteurId());
        boolean canImputer = identityPort.hasPermission("IMPUTER_COURRIER_GEC");
        boolean canManageGec = identityPort.hasPermission("MANAGE_GEC_COURRIER");

        if ("ANNULEE".equals(newStatut) && !isEmitter && !canImputer) {
            throw new GedAccessDeniedException("Seul l'émetteur ou un utilisateur autorisé à imputer peut annuler cette imputation.");
        }
        if (!isRecipient && !isEmitter && !canImputer && !canManageGec) {
            throw new GedAccessDeniedException("Vous n'êtes ni destinataire ni habilité à modifier cette imputation.");
        }
        if ("ANNULEE".equals(entity.getStatut()) && !"ANNULEE".equals(newStatut)) {
            throw new GedValidationException("Une imputation annulée ne peut plus être réactivée.");
        }

        entity.setStatut(newStatut);
        if ("TRAITEE".equals(newStatut) || "ANNULEE".equals(newStatut)) {
            entity.setTraiteeLe(Instant.now());
        } else {
            entity.setTraiteeLe(null);
        }
        GecImputationEntity saved = imputationRepository.save(entity);

        auditChainService.record(
                tenantId,
                doc.getId(),
                doc.getVersionCouranteId(),
                "GEC_IMPUTATION_STATUS_UPDATED",
                actor.userId(),
                support.safeActorUsername(actor),
                entity.getUniteDestinataireCode(),
                doc.getNiveauConfidentialite(),
                doc.getStatutCycleVie(),
                false,
                true,
                clientIp,
                Map.of("imputationId", saved.getId().toString(), "statut", newStatut)
        );

        return ImputationNodeResponse.from(saved, List.of());
    }

    public static List<ImputationNodeResponse> buildImputationTree(List<GecImputationEntity> flat) {
        if (flat == null || flat.isEmpty()) {
            return List.of();
        }
        Map<UUID, List<GecImputationEntity>> childrenByParent = new LinkedHashMap<>();
        List<GecImputationEntity> roots = new ArrayList<>();
        for (GecImputationEntity item : flat) {
            UUID parentId = item.getParentImputation() != null ? item.getParentImputation().getId() : null;
            if (parentId == null) {
                roots.add(item);
            } else {
                childrenByParent.computeIfAbsent(parentId, k -> new ArrayList<>()).add(item);
            }
        }
        return roots.stream().map(root -> toTreeNode(root, childrenByParent)).toList();
    }

    private static ImputationNodeResponse toTreeNode(
            GecImputationEntity current,
            Map<UUID, List<GecImputationEntity>> childrenByParent
    ) {
        List<ImputationNodeResponse> subNodes = childrenByParent
                .getOrDefault(current.getId(), List.of())
                .stream()
                .map(child -> toTreeNode(child, childrenByParent))
                .toList();
        return ImputationNodeResponse.from(current, subNodes);
    }
}
