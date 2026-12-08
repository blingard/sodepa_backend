package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDocumentVersionEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedDossierEntity;
import com.sodepa.erp.ged.core.infrastructure.entities.GedVerrouEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentRepository;
import com.sodepa.erp.ged.core.infrastructure.repo.GedDocumentVersionRepository;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.CollaboraSessionResponse;
import com.sodepa.erp.ged.core.presentation.dto.GedDtos.LockStatusResponse;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestration sécurisée des sessions d'édition/visualisation Collabora Online.
 * <p>
 * Applique les ACL documentaires, tente le Check-Out exclusif en mode {@code EDIT}
 * avec bascule automatique en lecture seule ({@code VIEW / LOCKED_BY_OTHER}) si un
 * autre rédacteur détient déjà le document, génère le filigrane dynamique serveur et
 * émet un jeton WOPI HMAC-SHA256 à durée de vie bornée.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedCollaboraSessionService {

    private static final DateTimeFormatter WATERMARK_DATE = DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC);

    private final GedProperties properties;
    private final GedDocumentRepository documentRepository;
    private final GedDocumentVersionRepository versionRepository;
    private final GedDossierService dossierService;
    private final GedAclRepository aclRepository;
    private final GedAclEvaluator aclEvaluator;
    private final GedIdentityPort identityPort;
    private final GedLockService lockService;
    private final GedWopiTokenService wopiTokenService;
    private final GedAuditChainService auditChainService;

    @Transactional
    public CollaboraSessionResponse openSession(UUID documentId, String requestedMode, String clientIp) {
        if (properties.getEditor().getProvider() != GedProperties.EditorProvider.COLLABORA) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "L'éditeur Collabora Online est désactivé dans la configuration.");
        }
        String collaboraUrl = requireHttpUrl(properties.getEditor().getCollaboraPublicUrl(),
                "ged.editor.collabora-public-url");
        String wopiBaseUrl = requireHttpUrl(properties.getEditor().getWopiBaseUrl(),
                "ged.editor.wopi-base-url");

        identityPort.requirePermission("VIEW_DOCUMENT_GED");
        GedActor actor = identityPort.requireCurrentActor();
        String tenantId = resolveTenant(actor);

        GedDocumentEntity doc = documentRepository.findByTenantIdAndId(tenantId, documentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Document GED introuvable."));

        List<GedDossierEntity> ancestors = dossierService.getAncestorChain(tenantId, doc.getDossier());
        List<GedAclEntity> acls = collectApplicableAcls(doc.getId(), ancestors);
        Instant now = Instant.now();

        if (!aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.READ, now)) {
            auditChainService.record(
                    tenantId, doc.getId(), doc.getVersionCouranteId(), "ACCESS_DENIED",
                    actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                    doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, false, clientIp,
                    Map.of("requiredRight", GedAclRight.READ.name(), "source", "COLLABORA_SESSION")
            );
            throw new GedAccessDeniedException("Accès refusé sur ce document GED.");
        }

        if (doc.getVersionCouranteId() == null) {
            throw new GedValidationException("Ce document ne possède aucune version exploitable dans Collabora.");
        }
        GedDocumentVersionEntity currentVersion = versionRepository.findByDocumentIdAndId(doc.getId(), doc.getVersionCouranteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Version courante introuvable."));

        boolean wantsEdit = requestedMode == null || requestedMode.isBlank() || "EDIT".equalsIgnoreCase(requestedMode.trim());
        String modeEffectif = "VIEW";
        String readOnlyReason = null;
        String sessionLockToken = null;
        GedVerrouEntity activeLock = null;

        if (!wantsEdit) {
            modeEffectif = "VIEW";
            readOnlyReason = "REQUESTED_VIEW";
            activeLock = lockService.getActiveLockForActor(doc.getId(), clientIp).orElse(null);
        } else if (!doc.getStatutCycleVie().allowsEditing()) {
            modeEffectif = "VIEW";
            readOnlyReason = "DOCUMENT_IMMUTABLE";
        } else if (!identityPort.hasPermission("ARCHIVE_DOCUMENT_GED")
                || !aclEvaluator.isAllowed(actor, doc, ancestors, acls, GedAclRight.WRITE, now)) {
            modeEffectif = "VIEW";
            readOnlyReason = "INSUFFICIENT_WRITE_RIGHTS";
            activeLock = lockService.getActiveLockForActor(doc.getId(), clientIp).orElse(null);
        } else {
            GedLockService.LockAcquisitionResult lockResult = lockService.tryAcquireOrRefreshForActor(actor, doc, clientIp);
            activeLock = lockResult.activeLock();
            if (lockResult.acquired() && activeLock != null) {
                modeEffectif = "EDIT";
                sessionLockToken = activeLock.getLockToken();
            } else {
                modeEffectif = "VIEW";
                readOnlyReason = "LOCKED_BY_OTHER";
            }
        }

        boolean canWrite = "EDIT".equals(modeEffectif);
        Duration tokenTtl = Duration.ofMinutes(Math.clamp(properties.getEditor().getLockTtlMinutes() * 2L, 15L, 240L));
        Instant tokenExpiresAt = now.plus(tokenTtl);

        String displayName = resolveDisplayName(actor);
        String accessToken = wopiTokenService.issueToken(new GedWopiTokenService.WopiTokenClaims(
                doc.getId(),
                tenantId,
                actor.userId(),
                actor.username(),
                displayName,
                canWrite,
                sessionLockToken,
                tokenExpiresAt
        ));

        String wopiSrc = wopiBaseUrl + "/wopi/files/" + doc.getId();
        String encodedSrc = URLEncoder.encode(wopiSrc, StandardCharsets.UTF_8);
        String actionUrl = collaboraUrl + "/browser/dist/cool.html?WOPISrc=" + encodedSrc + "&lang=fr"
                + (canWrite ? "" : "&permission=readonly");

        String watermarkText = computeWatermarkText(properties, doc, actor.username(), now);

        LockStatusResponse lockStatus = activeLock != null
                ? LockStatusResponse.from(activeLock, actor.userId())
                : LockStatusResponse.unlocked(doc.getId());

        auditChainService.record(
                tenantId, doc.getId(), currentVersion.getId(), "COLLABORA_SESSION_OPENED",
                actor.userId(), actor.username(), doc.getUniteEmettriceCode(),
                doc.getNiveauConfidentialite(), doc.getStatutCycleVie(), false, true, clientIp,
                Map.of(
                        "modeEffectif", modeEffectif,
                        "readOnlyReason", readOnlyReason == null ? "" : readOnlyReason,
                        "version", currentVersion.getNumeroAffiche()
                )
        );

        return new CollaboraSessionResponse(
                doc.getId(),
                modeEffectif,
                readOnlyReason,
                actionUrl,
                accessToken,
                tokenExpiresAt.toEpochMilli(),
                sessionLockToken,
                activeLock != null ? activeLock.getExpireLe() : null,
                watermarkText,
                lockStatus
        );
    }

    static String computeWatermarkText(GedProperties props, GedDocumentEntity doc, String username, Instant now) {
        if (!props.getEditor().isWatermarkOnView() || !doc.getNiveauConfidentialite().requiresDynamicWatermark()) {
            return null;
        }
        String safeUser = (username == null || username.isBlank()) ? "utilisateur" : username.trim();
        return "SODEPA — " + doc.getNiveauConfidentialite().name() + " — " + safeUser + " — " + WATERMARK_DATE.format(now);
    }

    private List<GedAclEntity> collectApplicableAcls(UUID documentId, List<GedDossierEntity> ancestors) {
        List<GedAclEntity> combined = new ArrayList<>(aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, documentId));
        if (ancestors != null && !ancestors.isEmpty()) {
            List<UUID> folderIds = ancestors.stream().map(GedDossierEntity::getId).toList();
            combined.addAll(aclRepository.findByCibleTypeAndCibleIdIn(GedAclTargetType.DOSSIER, folderIds));
        }
        return combined;
    }

    private static String requireHttpUrl(String raw, String propName) {
        if (raw == null || raw.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Configuration manquante pour " + propName + ".");
        }
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            if ((!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) || uri.getHost() == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "URL HTTP/HTTPS invalide pour " + propName + ".");
            }
            return raw.trim().replaceAll("/+$", "");
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "URL invalide pour " + propName + ".");
        }
    }

    private String resolveTenant(GedActor actor) {
        if (!properties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank()) {
            return properties.getMultiTenant().getDefaultTenantId();
        }
        return actor.tenantId();
    }

    private static String resolveDisplayName(GedActor actor) {
        if (actor.displayName() != null && !actor.displayName().isBlank()) {
            return actor.displayName().trim();
        }
        return actor.username() != null ? actor.username() : actor.userId();
    }
}
