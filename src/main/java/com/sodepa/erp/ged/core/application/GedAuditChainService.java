package com.sodepa.erp.ged.core.application;

import com.sodepa.erp.ged.core.domain.ConfidentialityLevel;
import com.sodepa.erp.ged.core.domain.DocumentLifecycleStatus;
import com.sodepa.erp.ged.core.infrastructure.analytics.PostgresGedAuditAnalyticsAdapter;
import com.sodepa.erp.ged.core.infrastructure.entities.GedAuditEvenementEntity;
import com.sodepa.erp.ged.core.infrastructure.repo.GedAuditEvenementRepository;
import com.sodepa.erp.ged.core.spi.GedAuditAnalyticsPort;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Service d'audit probant du noyau GED.
 * <p>
 * Persiste un enregistrement chaîné cryptographiquement ({@code SHA-256}) dans
 * {@code ged_audit_evenement} et diffuse l'événement analytique vers {@link GedAuditAnalyticsPort}.
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GedAuditChainService {

    private final GedAuditEvenementRepository auditRepository;
    private final GedAuditAnalyticsPort analyticsPort;

    @Transactional
    public synchronized void record(
            String tenantId,
            UUID documentId,
            UUID versionId,
            String action,
            String acteurId,
            String acteurUsername,
            String uniteCode,
            ConfidentialityLevel confidentiality,
            DocumentLifecycleStatus status,
            boolean publicExterne,
            boolean succes,
            String adresseIp,
            Map<String, Object> details
    ) {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();
        String safeTenant = (tenantId == null || tenantId.isBlank()) ? "default" : tenantId;
        String safeAction = (action == null || action.isBlank()) ? "UNKNOWN" : action;
        String safeActor = (acteurId == null || acteurId.isBlank()) ? "ANONYMOUS" : acteurId;

        Map<String, Object> fullDetails = new LinkedHashMap<>();
        if (details != null) {
            fullDetails.putAll(details);
        }
        fullDetails.putIfAbsent("succes", succes);
        fullDetails.putIfAbsent("publicExterne", publicExterne);
        if (confidentiality != null) {
            fullDetails.putIfAbsent("niveauConfidentialite", confidentiality.name());
        }
        if (status != null) {
            fullDetails.putIfAbsent("statutCycleVie", status.name());
        }

        GedAuditAnalyticsPort.GedAnalyticsAuditEvent analyticsEvent = new GedAuditAnalyticsPort.GedAnalyticsAuditEvent(
                eventId,
                safeTenant,
                documentId,
                versionId,
                safeAction,
                safeActor,
                acteurUsername,
                uniteCode,
                confidentiality,
                status,
                publicExterne,
                succes,
                adresseIp,
                fullDetails,
                now
        );

        // Si le fournisseur actif est déjà l'adaptateur PostgreSQL, celui-ci écrit directement dans ged_audit_evenement.
        if (analyticsPort instanceof PostgresGedAuditAnalyticsAdapter) {
            analyticsPort.recordAuditEvent(analyticsEvent);
            return;
        }

        String previousHash = auditRepository.findTopByOrderByHorodatageDescIdDesc()
                .map(GedAuditEvenementEntity::getHashChainage)
                .orElse("GENESIS");
        String hashChainage = PostgresGedAuditAnalyticsAdapter.computeChainedHash(
                previousHash, safeTenant, documentId, safeAction, safeActor, now, fullDetails);

        GedAuditEvenementEntity entity = GedAuditEvenementEntity.builder()
                .id(eventId)
                .tenantId(safeTenant)
                .documentId(documentId)
                .action(safeAction)
                .acteurId(safeActor)
                .adresseIp(adresseIp)
                .details(fullDetails)
                .hashChainage(hashChainage)
                .horodatage(now)
                .build();
        auditRepository.save(entity);

        analyticsPort.recordAuditEvent(analyticsEvent);
    }

    @Transactional(readOnly = true)
    public List<GedAuditEvenementEntity> listDocumentAudit(String tenantId, UUID documentId, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 200));
        return auditRepository.findByTenantIdAndDocumentIdOrderByHorodatageDesc(
                tenantId, documentId, PageRequest.of(0, safeLimit));
    }
}
