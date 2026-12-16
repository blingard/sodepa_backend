package com.sodepa.erp.ged.core.courrier.application;

import com.sodepa.erp.ged.core.application.GedDocumentCoreService;
import com.sodepa.erp.ged.core.config.GedProperties;
import com.sodepa.erp.ged.core.courrier.infrastructure.entities.GecCourrierEntity;
import com.sodepa.erp.ged.core.domain.GedAccessDeniedException;
import com.sodepa.erp.ged.core.domain.GedAclRight;
import com.sodepa.erp.ged.core.domain.GedPrincipalType;
import com.sodepa.erp.ged.core.domain.GedAclTargetType;
import com.sodepa.erp.ged.core.domain.GedPipelineEvents.GedDocumentIndexEvent;
import com.sodepa.erp.ged.core.domain.GedValidationException;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAclEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAclRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import com.sodepa.erp.ged.core.spi.GedDirectoryPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort;
import com.sodepa.erp.ged.core.spi.GedIdentityPort.GedActor;
import com.sodepa.erp.ged.core.spi.GedNotificationPort;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Fonctions transverses partagées par les services GEC (isolation tenant, validation organigramme,
 * propagation ACL, métriques ClickHouse non bloquantes et notifications sécurisées).
 */
@Component
@ConditionalOnProperty(prefix = "ged.courrier", name = "enabled", havingValue = "true", matchIfMissing = true)
@Slf4j
public class GecSupport {

    static final Set<String> CLOSED_COURRIER_STATUSES = Set.of("TRAITE", "EXPEDIE", "CLOTURE", "ARCHIVE");

    private final GedProperties gedProperties;
    private final GedDirectoryPort directoryPort;
    private final GedAclRepository aclRepository;
    private final GedAuditAnalyticsPort analyticsPort;
    private final GedNotificationPort notificationPort;
    private final ApplicationEventPublisher eventPublisher;

    @Autowired
    public GecSupport(
            GedProperties gedProperties,
            GedDirectoryPort directoryPort,
            GedAclRepository aclRepository,
            GedAuditAnalyticsPort analyticsPort,
            GedNotificationPort notificationPort,
            @Autowired(required = false) ApplicationEventPublisher eventPublisher
    ) {
        this.gedProperties = gedProperties;
        this.directoryPort = directoryPort;
        this.aclRepository = aclRepository;
        this.analyticsPort = analyticsPort;
        this.notificationPort = notificationPort;
        this.eventPublisher = eventPublisher;
    }

    public GecSupport(
            GedProperties gedProperties,
            GedDirectoryPort directoryPort,
            GedAclRepository aclRepository,
            GedAuditAnalyticsPort analyticsPort,
            GedNotificationPort notificationPort
    ) {
        this(gedProperties, directoryPort, aclRepository, analyticsPort, notificationPort, null);
    }

    public GedActor requireAnyPermission(GedIdentityPort identityPort, String... permissions) {
        GedActor actor = identityPort.requireCurrentActor();
        for (String perm : permissions) {
            if (identityPort.hasPermission(perm)) {
                return actor;
            }
        }
        throw new GedAccessDeniedException(
                "Permission GEC requise (" + String.join(" ou ", permissions) + ").");
    }

    public String resolveTenant(GedActor actor) {
        return (!gedProperties.getMultiTenant().isEnabled() || actor.tenantId() == null || actor.tenantId().isBlank())
                ? gedProperties.getMultiTenant().getDefaultTenantId()
                : actor.tenantId();
    }

    public String normalizeCode(String raw, String fieldLabel) {
        if (raw == null || raw.isBlank()) {
            throw new GedValidationException(fieldLabel + " est obligatoire.");
        }
        return raw.trim().toUpperCase(Locale.ROOT);
    }

    public String validateActiveUnit(String rawUnitCode) {
        String code = normalizeCode(rawUnitCode, "Le code unité destinataire");
        GedDirectoryPort.GedOrgUnit unit = directoryPort.findUnitByCode(code)
                .orElseThrow(() -> new GedValidationException(
                        "Unité organisationnelle destinataire introuvable : " + code));
        if (!unit.active()) {
            throw new GedValidationException("L'unité organisationnelle '" + code + "' est inactive.");
        }
        return unit.code();
    }

    public String validateActivePoste(String rawPosteCode, String expectedUnitCode) {
        if (rawPosteCode == null || rawPosteCode.isBlank()) {
            return null;
        }
        String code = rawPosteCode.trim().toUpperCase(Locale.ROOT);
        GedDirectoryPort.GedOrgPoste poste = directoryPort.findPosteByCode(code)
                .orElseThrow(() -> new GedValidationException("Poste destinataire introuvable : " + code));
        if (!poste.active()) {
            throw new GedValidationException("Le poste destinataire '" + code + "' est inactif.");
        }
        if (poste.unitCode() != null && !poste.unitCode().isBlank()
                && !poste.unitCode().equalsIgnoreCase(expectedUnitCode)) {
            throw new GedValidationException(
                    "Le poste '" + code + "' n'appartient pas à l'unité '" + expectedUnitCode + "'.");
        }
        return poste.code();
    }

    public void grantDocumentAclIfMissing(
            UUID documentId,
            GedPrincipalType principalType,
            String principalId,
            List<GedAclRight> rights,
            String grantorUserId,
            Instant now
    ) {
        if (documentId == null || principalId == null || principalId.isBlank() || rights == null || rights.isEmpty()) {
            return;
        }
        String safePrincipal = principalId.trim();
        String safeGrantor = (grantorUserId == null || grantorUserId.isBlank()) ? "SYSTEM" : grantorUserId;
        List<GedAclEntity> existing = aclRepository.findByCibleTypeAndCibleId(GedAclTargetType.DOCUMENT, documentId);
        boolean added = false;
        for (GedAclRight right : rights) {
            boolean alreadyExists = existing.stream().anyMatch(rule ->
                    !rule.isDeny()
                            && rule.getPrincipalType() == principalType
                            && safePrincipal.equalsIgnoreCase(rule.getPrincipalId())
                            && rule.getDroit() == right
            );
            if (!alreadyExists) {
                GedAclEntity saved = aclRepository.save(GedAclEntity.builder()
                        .id(UUID.randomUUID())
                        .cibleType(GedAclTargetType.DOCUMENT)
                        .cibleId(documentId)
                        .principalType(principalType)
                        .principalId(safePrincipal)
                        .droit(right)
                        .deny(false)
                        .expireLe(null)
                        .accordePar(safeGrantor)
                        .creeLe(now)
                        .build());
                existing.add(saved);
                added = true;
            }
        }
        if (added && eventPublisher != null) {
            eventPublisher.publishEvent(new GedDocumentIndexEvent(documentId, null, null, false, false));
        }
    }

    public void recordCourrierMetricSafe(
            GecCourrierEntity courrier,
            String uniteCode,
            String statutSla,
            Double delaiImputationHeures,
            Double delaiTraitementHeures
    ) {
        if (courrier == null || courrier.getDocument() == null) {
            return;
        }
        try {
            String safeUnite = (uniteCode != null && !uniteCode.isBlank())
                    ? uniteCode
                    : courrier.getDocument().getUniteEmettriceCode();
            analyticsPort.recordCourrierMetric(new GedAuditAnalyticsPort.GedCourrierMetricEvent(
                    UUID.randomUUID(),
                    courrier.getDocument().getTenantId(),
                    courrier.getId(),
                    courrier.getDocument().getId(),
                    courrier.getSens(),
                    safeUnite != null ? safeUnite : "SERV_COURRIER",
                    courrier.getPriorite(),
                    statutSla,
                    delaiImputationHeures,
                    delaiTraitementHeures,
                    courrier.getCorrespondant() != null ? courrier.getCorrespondant().getId() : null,
                    Instant.now()
            ));
        } catch (Exception ex) {
            log.warn("Échec non bloquant d'envoi métrique GEC pour courrier {} : {}",
                    courrier.getId(), ex.getMessage());
        }
    }

    public void sendNotificationSafe(
            String recipientDisplayName,
            String subject,
            String body,
            String eventType,
            UUID courrierId,
            Map<String, String> variables,
            String idempotencyKey
    ) {
        try {
            notificationPort.notify(new GedNotificationPort.GedNotificationCommand(
                    null,
                    recipientDisplayName,
                    null,
                    null,
                    subject,
                    body,
                    eventType,
                    "GEC_COURRIER",
                    courrierId != null ? courrierId.toString() : null,
                    Set.of("IN_APP"),
                    variables != null ? variables : Map.of(),
                    idempotencyKey
            ));
        } catch (Exception ex) {
            log.warn("Échec non bloquant de notification GEC ({}) pour courrier {} : {}",
                    eventType, courrierId, ex.getMessage());
        }
    }

    public boolean isClosedStatus(String statutTraitement) {
        return statutTraitement != null && CLOSED_COURRIER_STATUSES.contains(statutTraitement.toUpperCase(Locale.ROOT));
    }

    public String safeActorUsername(GedActor actor) {
        return (actor.username() != null && !actor.username().isBlank()) ? actor.username() : actor.userId();
    }

    public boolean canAccessCourrier(GedDocumentCoreService coreService, GedActor actor, GecCourrierEntity courrier) {
        return coreService.hasDocumentRight(actor, courrier.getDocument(), GedAclRight.READ);
    }
}
